import unittest
from pathlib import Path

import yaml

from infra.tests import mongodb_backup_fakes as fakes


ROOT = Path(__file__).resolve().parents[2]
TEMPLATE = ROOT / "infra/cloudformation/career-form-base.yaml"
BACKUP = fakes.load_script("mongodb-backup.py", "mongodb_backup_bucket_config")


class CloudFormationLoader(yaml.SafeLoader):
    """CloudFormation의 짧은 함수 표기(!Ref, !Sub, !GetAtt)를 값만 남겨 읽는다."""


CloudFormationLoader.add_multi_constructor("!", lambda loader, suffix, node: node.value)


class MongoDBBackupBucketConfigTest(unittest.TestCase):
    def setUp(self) -> None:
        template = yaml.load(TEMPLATE.read_text(encoding="utf-8"), Loader=CloudFormationLoader)
        self.resources = template["Resources"]
        self.bucket = self.resources["BackupBucket"]["Properties"]
        self.prefix = BACKUP.parse_s3_uri(fakes.REMOTE)[1]

    def test_bucket_blocks_every_kind_of_public_access(self) -> None:
        self.assertEqual(
            {"BlockPublicAcls": True, "BlockPublicPolicy": True,
             "IgnorePublicAcls": True, "RestrictPublicBuckets": True},
            self.bucket["PublicAccessBlockConfiguration"],
        )
        self.assertNotIn("AWS::S3::BucketPolicy", {item["Type"] for item in self.resources.values()})

    def test_backups_expire_after_thirty_days(self) -> None:
        rules = self.bucket["LifecycleConfiguration"]["Rules"]
        rule = next(item for item in rules if item.get("Prefix") == f"{self.prefix}/")
        self.assertEqual("Enabled", rule["Status"])
        self.assertEqual(30, rule["ExpirationInDays"])

    def test_bucket_survives_stack_deletion(self) -> None:
        self.assertEqual("Retain", self.resources["BackupBucket"]["DeletionPolicy"])
        self.assertEqual("Retain", self.resources["BackupBucket"]["UpdateReplacePolicy"])

    def test_database_role_can_reach_the_backup_path(self) -> None:
        role = self.resources["DbRole"]["Properties"]
        self.assertEqual("ec2-project", role["RoleName"])
        statements = role["Policies"][0]["PolicyDocument"]["Statement"]
        writable = next(item for item in statements if "s3:PutObject" in item["Action"])
        self.assertIn(f"${{BackupBucket.Arn}}/{self.prefix}/*", writable["Resource"])

    def test_no_resource_embeds_an_account_number(self) -> None:
        self.assertEqual("career-form-backups-${AWS::AccountId}", self.bucket["BucketName"])
        self.assertNotRegex(TEMPLATE.read_text(encoding="utf-8"), r"(?<!\d)\d{12}(?!\d)")


if __name__ == "__main__":
    unittest.main()
