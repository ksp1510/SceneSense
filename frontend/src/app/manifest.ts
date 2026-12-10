import type { MetadataRoute } from "next";

/** Web app manifest. Offline caching (service worker) is a later phase. */
export default function manifest(): MetadataRoute.Manifest {
  return {
    name: "SceneSense",
    short_name: "SceneSense",
    description: "Camera settings for the scene in front of you, with the reasons behind them.",
    start_url: "/home",
    display: "standalone",
    background_color: "#0b0c0e",
    theme_color: "#0b0c0e",
    icons: [{ src: "/favicon.ico", sizes: "any", type: "image/x-icon" }],
  };
}
