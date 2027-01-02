import { renderToString } from "react-dom/server";
import { SiteApp } from "./SiteApp";

/** The body of a public page before any script runs. */
export const renderPage = (path: string) =>
  renderToString(<SiteApp path={path} />);
