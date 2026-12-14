import React from "react";
import ReactDOM from "react-dom/client";

import "../../src/styles/global.css";
import "../../src/styles/extension-theme.css";
import { App } from "./App";

ReactDOM.createRoot(document.getElementById("root")!).render(
  <React.StrictMode>
    <App sparkleUrl="/autofill-sparkle.webp" />
  </React.StrictMode>,
);
