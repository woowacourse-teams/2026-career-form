import type { ReactNode } from "react";
import { CONTACT_EMAIL, COPYRIGHT } from "../operator";
import { SiteLink } from "../site-navigation";
import { useStoreUrl } from "../store-link";
import { useHandoff } from "./handoff";
import { SendToPc } from "./SendToPc";
import logo from "./assets/logo.webp";
import closingArt from "./assets/C5.webp";
import brand from "./brand.module.css";

export type InstallHandler = () => void;

export function InstallLink({
  onInstall,
  className = brand.primary,
  children = "Chrome에 추가",
}: {
  onInstall: InstallHandler;
  className?: string;
  children?: ReactNode;
}) {
  const storeUrl = useStoreUrl();
  return (
    <a
      className={className}
      href={storeUrl}
      target="_blank"
      rel="noopener noreferrer"
      onClick={onInstall}
    >
      {children}
    </a>
  );
}

export function BrandHeader({
  onInstall,
  fixed = false,
}: {
  onInstall: InstallHandler;
  fixed?: boolean;
}) {
  const handoff = useHandoff();
  return (
    <header className={fixed ? brand.headerFixed : brand.headerSticky}>
      <div className={brand.headerInner}>
        <SiteLink className={brand.logo} href="/">
          <img src={logo} alt="" />
          커리어폼
        </SiteLink>
        {handoff ? (
          <SendToPc className={brand.headerInstall} />
        ) : (
          <InstallLink onInstall={onInstall} className={brand.headerInstall} />
        )}
      </div>
    </header>
  );
}

const footerLinks = [
  ["/", "홈"],
  ["/tech/", "기술 소개"],
  ["/privacy/", "개인정보처리방침"],
  ["/terms/", "이용약관"],
] as const;

export function BrandFooter({ current }: { current?: string }) {
  return (
    <footer className={brand.footer}>
      <div className={brand.footerInner}>
        <span>{COPYRIGHT}</span>
        <nav aria-label="안내 페이지">
          {footerLinks.map(([href, label]) => (
            <SiteLink
              key={href}
              href={href}
              aria-current={current === href ? "page" : undefined}
            >
              {label}
            </SiteLink>
          ))}
        </nav>
        <a href={`mailto:${CONTACT_EMAIL}`}>{CONTACT_EMAIL}</a>
      </div>
    </footer>
  );
}

export function ClosingCta({ onInstall }: { onInstall: InstallHandler }) {
  const handoff = useHandoff();
  return (
    <section className={brand.cta} aria-labelledby="closing-title">
      <div className={brand.ctaText}>
        <h2 id="closing-title">
          다음 지원서부터,
          <br />
          커리어폼이 채울게요.
        </h2>
        {handoff ? (
          <SendToPc className={brand.ctaButton} />
        ) : (
          <InstallLink onInstall={onInstall} className={brand.ctaButton} />
        )}
      </div>
      <img
        className={brand.ctaArt}
        src={closingArt}
        alt="체크 표시를 든 카피바라"
      />
    </section>
  );
}
