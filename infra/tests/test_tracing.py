import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
ENTRYPOINT = ROOT / 'backend/docker-entrypoint.sh'


class TracingEntrypointTest(unittest.TestCase):
    def run_entrypoint(self, overrides):
        with tempfile.TemporaryDirectory() as directory:
            executable = Path(directory) / 'java'
            executable.write_text('#!/bin/sh\nprintf "options=%s\\n" "$JAVA_TOOL_OPTIONS"\nprintf "arg=%s\\n" "$@"\n')
            executable.chmod(0o755)
            env = {'PATH': directory + ':' + os.environ['PATH'], **overrides}
            return subprocess.run(['sh', str(ENTRYPOINT), 'java', '-jar', 'application.jar'],
                                  env=env, text=True, capture_output=True)

    def test_disabled_preserves_existing_jvm_options_and_arguments(self):
        result = self.run_entrypoint({'JAVA_TOOL_OPTIONS': '-Xmx256m'})
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn('options=-Xmx256m\n', result.stdout)
        self.assertNotIn('-javaagent:', result.stdout)
        self.assertIn('arg=application.jar', result.stdout)

    def test_enabled_adds_agent_without_replacing_jvm_options(self):
        result = self.run_entrypoint({'CAREER_FORM_OTEL_ENABLED': 'true',
            'OTEL_EXPORTER_OTLP_ENDPOINT': 'http://ingest:4318',
            'JAVA_TOOL_OPTIONS': '-Xmx256m'})
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn('-Xmx256m -javaagent:/otel/opentelemetry-javaagent.jar', result.stdout)

    def test_enabled_requires_explicit_endpoint_and_does_not_echo_headers(self):
        result = self.run_entrypoint({'CAREER_FORM_OTEL_ENABLED': 'true',
                                      'OTEL_EXPORTER_OTLP_HEADERS': 'synthetic-secret'})
        self.assertNotEqual(0, result.returncode)
        self.assertNotIn('synthetic-secret', result.stdout + result.stderr)

    def test_invalid_toggle_fails_before_starting_java(self):
        result = self.run_entrypoint({'CAREER_FORM_OTEL_ENABLED': 'tru'})
        self.assertNotEqual(0, result.returncode)
        self.assertNotIn('arg=', result.stdout)

class TracingComposeTest(unittest.TestCase):
    def test_profile_scoped_env_file_supplies_toggle_credentials_and_jvm_options(self):
        import json
        with tempfile.TemporaryDirectory() as directory:
            settings = Path(directory) / 'dev.env'
            settings.write_text('CAREER_FORM_OTEL_ENABLED=true\n'
                                'OTEL_EXPORTER_OTLP_ENDPOINT=http://ingest:4318\n'
                                'OTEL_EXPORTER_OTLP_HEADERS=Authorization=synthetic\n'
                                'JAVA_TOOL_OPTIONS=-Xmx256m\n')
            env = {**os.environ, 'CAREER_FORM_OTEL_ENV_FILE': str(settings),
                'SPRING_PROFILES_ACTIVE': 'dev', 'SPRING_MONGODB_URI': 'mongodb://synthetic/db',
                'OPENAI_API_KEY': 'synthetic', 'BACKEND_PORT': '18081',
                'BACKEND_IMAGE': 'synthetic@sha256:' + 'a' * 64}
            result = subprocess.run(['docker', 'compose', '-f', str(ROOT / 'infra/compose.deploy.yaml'),
                'config', '--format', 'json'], env=env, capture_output=True, text=True)
            self.assertEqual(0, result.returncode, result.stderr)
            backend = json.loads(result.stdout)['services']['backend']['environment']
            self.assertEqual('true', backend['CAREER_FORM_OTEL_ENABLED'])
            self.assertEqual('-Xmx256m', backend['JAVA_TOOL_OPTIONS'])
            self.assertEqual('Authorization=synthetic', backend['OTEL_EXPORTER_OTLP_HEADERS'])
            self.assertEqual('deployment.environment.name=dev', backend['OTEL_RESOURCE_ATTRIBUTES'])

    def test_tempo_requires_opt_in_and_has_no_public_ingest_or_query_port(self):
        import yaml
        compose = yaml.safe_load((ROOT / 'infra/monitoring/compose.yaml').read_text())
        tempo = compose['services']['tempo']
        self.assertEqual(['tracing'], tempo['profiles'])
        self.assertFalse(tempo.get('ports'))
        self.assertRegex(tempo['image'], r'@sha256:[a-f0-9]{64}$')
        data = next(v for v in tempo['volumes'] if v['target'] == '/var/tempo')
        self.assertFalse(data['bind']['create_host_path'])


class TracingCorrelationConfigTest(unittest.TestCase):
    FILL_ID = '0b9f6c1e-3d2a-4f5b-8c7d-9e0f1a2b3c4d'

    def agent(self):
        lines = (ROOT / 'backend/otel/agent.properties').read_text().splitlines()
        return dict(line.split('=', 1) for line in lines if '=' in line)

    def test_agent_collects_every_trace_and_captures_only_the_fill_header(self):
        agent = self.agent()
        self.assertEqual('always_on', agent['otel.traces.sampler'])
        self.assertNotIn('otel.traces.sampler.arg', agent)
        self.assertEqual('X-Career-Form-Fill-Id',
                         agent['otel.instrumentation.http.server.capture-request-headers'])

    def test_alloy_keeps_only_validated_fill_id_and_drops_actuator_spans(self):
        import re
        alloy = (ROOT / 'infra/monitoring/alloy/monitoring.alloy').read_text()
        kept = re.search(r'keep_keys\(attributes, \[("http\.request\.method".*?)\]\)', alloy).group(1)
        self.assertIn('"fillId"', kept)
        self.assertNotIn('http.request.header', kept)
        self.assertNotIn('url.path', kept)
        pattern = re.search(r'not IsMatch\(attributes\["fillId"\], "([^"]+)"\)', alloy).group(1)
        self.assertRegex(self.FILL_ID, pattern)
        for unsafe in ('synthetic', self.FILL_ID.upper(), self.FILL_ID + ' extra', 'x' + self.FILL_ID):
            self.assertNotRegex(unsafe, pattern)
        self.assertLess(alloy.index('not IsMatch(attributes["fillId"]'), alloy.index('keep_keys(attributes, ["http'))
        actuator = re.search(r'IsMatch\(attributes\["url\.path"\], "([^"]+)"\)', alloy).group(1)
        for path in ('/actuator', '/actuator/health', '/actuator/prometheus'):
            self.assertRegex(path, actuator)
        for path in ('/api/v1/fields/analyze', '/actuators', '/api/actuator/health'):
            self.assertNotRegex(path, actuator)

    def test_alloy_drops_probe_requests_by_route_and_database_handshakes(self):
        import re
        alloy = (ROOT / 'infra/monitoring/alloy/monitoring.alloy').read_text()
        dropped = re.search(r'otelcol\.processor\.filter "safe_traces".*?span = \[(.*?)\n    \]', alloy, re.S).group(1)
        route = re.search(r'IsMatch\(attributes\["http\.route"\], "([^"]+)"\)', dropped).group(1)
        self.assertRegex('/actuator/health/**', route)
        self.assertNotRegex('/api/v1/fields/analyze', route)
        self.assertIn('Len(links) > 0', dropped)
        # The driver sends hello every few seconds on each connection.
        for key in ('db.operation.name', 'db.operation'):
            self.assertIn(f'attributes["{key}"] == "hello"', dropped)

    def test_loki_links_log_trace_id_to_tempo(self):
        import re
        import yaml
        sources = yaml.safe_load((ROOT / 'infra/monitoring/grafana/provisioning/datasources/datasources.yaml')
                                 .read_text())['datasources']
        fields = {field['name']: field for field in
                  next(source for source in sources if source['uid'] == 'loki')['jsonData']['derivedFields']}
        self.assertIn('requestId', fields)
        trace = fields['traceId']
        self.assertEqual('tempo', trace['datasourceUid'])
        line = ('INFO [requestId=11111111-2222-3333-4444-555555555555 fillId=' + self.FILL_ID +
                ' traceId=0af7651916cd43dd8448eb211c80319c] 1 --- API_RESULT')
        self.assertEqual('0af7651916cd43dd8448eb211c80319c', re.search(trace['matcherRegex'], line).group(1))
        self.assertIsNone(re.search(trace['matcherRegex'], line.replace('0af7651916cd43dd8448eb211c80319c', 'none')))
        self.assertEqual(self.FILL_ID, re.search(fields['fillId']['matcherRegex'], line).group(1))
        self.assertIsNone(re.search(fields['fillId']['matcherRegex'], line.replace(self.FILL_ID, 'none')))
        pattern = yaml.safe_load((ROOT / 'backend/src/main/resources/application.yml').read_text())
        self.assertEqual('%5p [requestId=%X{requestId:-none} fillId=%X{fillId:-none} traceId=%X{trace_id:-none}]',
                         pattern['logging']['pattern']['level'])


class MetricExemplarConfigTest(unittest.TestCase):
    def test_agent_scrapes_backend_metrics_in_a_format_that_carries_exemplars(self):
        import re
        alloy = (ROOT / 'infra/monitoring/alloy/config.alloy').read_text()
        backend = re.search(r'prometheus\.scrape "backend" \{(.*?)\n\}', alloy, re.S).group(1)
        self.assertIn('scrape_protocols = ["OpenMetricsText1.0.0", "PrometheusText0.0.4"]', backend)
        host = re.search(r'prometheus\.scrape "host" \{(.*?)\n\}', alloy, re.S).group(1)
        self.assertNotIn('scrape_protocols', host)

    def test_prometheus_stores_a_bounded_number_of_exemplars(self):
        import yaml
        compose = yaml.safe_load((ROOT / 'infra/monitoring/compose.yaml').read_text())
        self.assertIn('--enable-feature=exemplar-storage', compose['services']['prometheus']['command'])
        config = yaml.safe_load((ROOT / 'infra/monitoring/prometheus.yaml').read_text())
        self.assertEqual(10000, config['storage']['exemplars']['max_exemplars'])

    def test_grafana_links_metric_exemplars_to_tempo_on_the_latency_panel(self):
        import json
        import yaml
        sources = yaml.safe_load((ROOT / 'infra/monitoring/grafana/provisioning/datasources/datasources.yaml')
                                 .read_text())['datasources']
        prometheus = next(source for source in sources if source['uid'] == 'prometheus')
        self.assertEqual([{'name': 'trace_id', 'datasourceUid': 'tempo'}],
                         prometheus['jsonData']['exemplarTraceIdDestinations'])
        panels = json.loads((ROOT / 'infra/monitoring/grafana/dashboards/backend.json').read_text())['panels']
        targets = [target for panel in panels for target in panel.get('targets', [])]
        latency = [target for target in targets if 'http_server_requests_seconds_bucket' in target.get('expr', '')]
        self.assertTrue(latency)
        self.assertTrue(all(target.get('exemplar') is True for target in latency))
        self.assertFalse(any(target.get('exemplar') for target in targets if target not in latency))


class TracedMethodListTest(unittest.TestCase):
    SOURCES = (ROOT / 'backend/src/main/java', ROOT / 'backend/careerform-ai/src/main/java')
    ANALYSIS = 'com.careerform.formanalysis.'

    def traced(self):
        lines = (ROOT / 'backend/otel/agent.properties').read_text().splitlines()
        value = next(line.split('=', 1)[1] for line in lines
                     if line.startswith('otel.instrumentation.methods.include='))
        traced = {}
        for entry in value.split(';'):
            name, methods = entry.rstrip(']').split('[')
            self.assertNotIn(name, traced, 'class listed twice')
            traced[name] = methods.split(',')
        return traced

    def test_every_traced_method_is_defined_in_the_named_class(self):
        import re
        for name, methods in self.traced().items():
            relative = name.replace('.', '/') + '.java'
            source = next((root / relative for root in self.SOURCES if (root / relative).is_file()), None)
            self.assertIsNotNone(source, name)
            text = source.read_text()
            for method in methods:
                definition = r'^[ \t]+(?:(?:public|private|protected|static|final)[ \t]+)*[\w<>\[\], .?]+[ \t]+%s\(' % method
                self.assertRegex(text, re.compile(definition, re.M), f'{name}[{method}]')

    def test_every_autofill_api_and_the_shared_model_call_are_traced(self):
        traced = self.traced()
        expected = {
            'adapter.field.application.service.FieldsAnalysisService': {'analyze'},
            'adapter.preparation.application.service.PreparationAnalysisService': {'analyze'},
            'generic.field.application.service.GenericFieldsService': {'analyze'},
            'generic.section.application.service.SectionClassificationService': {'classify'},
            'generic.interaction.application.service.InteractionDecisionService': {'decide'},
            'policy.application.routing.FormAnalysisRouter': {'route', 'routeGeneric'},
            'ai.analyzer.choice.ChoiceFieldAnalyzer': {'resolve', 'resolveSection', 'call'},
        }
        for name, methods in expected.items():
            self.assertEqual(methods, set(traced.get(self.ANALYSIS + name, [])), name)
        self.assertEqual({'choose', 'answer'}, set(traced.get('com.careerform.ai.jev.JevClient', [])))


if __name__ == '__main__':
    unittest.main()
