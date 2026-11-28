const REPO_PATTERN = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;

function resolveRepo() {
  const explicit = (process.env.GITHUB_REPO || "").trim();
  if (explicit && REPO_PATTERN.test(explicit)) return explicit;

  const owner = (process.env.VERCEL_GIT_REPO_OWNER || "").trim();
  const slug = (process.env.VERCEL_GIT_REPO_SLUG || "").trim();
  const inferred = owner && slug ? `${owner}/${slug}` : "";
  return REPO_PATTERN.test(inferred) ? inferred : "";
}

async function fetchLatestRelease(repo, token) {
  const headers = {
    Accept: "application/vnd.github+json",
    "User-Agent": "QuickMap-Landing-APK-Relay/1.0",
    "X-GitHub-Api-Version": "2022-11-28",
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const urls = [
    `https://api.github.com/repos/${repo}/releases/tags/latest`,
    `https://api.github.com/repos/${repo}/releases/latest`,
  ];

  for (const url of urls) {
    const response = await fetch(url, { headers });
    if (response.ok) {
      return await response.json();
    }
    if (response.status === 401 || response.status === 403) {
      return null;
    }
  }
  return null;
}

function sendUnavailable(req, res, isMissingToken) {
  res.setHeader("Cache-Control", "no-store");
  const accept = String(req.headers?.accept || "");
  if (accept.includes("text/html")) {
    res.setHeader("Content-Type", "text/html; charset=utf-8");
    const guidance = isMissingToken
      ? "If your GitHub repository is private, add a read-only GITHUB_TOKEN (Contents: Read) in Vercel Environment Variables and redeploy."
      : "Push to main or run the Build Quick Map Release APK workflow in GitHub Actions to publish the first APK.";
    return res.status(503).send(
      `<!doctype html><html lang="en"><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width,initial-scale=1"/><title>Quick Map APK Pending</title><style>body{font-family:system-ui,-apple-system,sans-serif;background:#0f172a;color:#f8fafc;display:grid;place-items:center;min-height:100vh;margin:0;padding:24px}.card{max-width:460px;background:#1e293b;border:1px solid #334155;border-radius:20px;padding:28px;text-align:center}h1{margin:0 0 12px;font-size:20px}p{margin:0 0 20px;color:#cbd5e1;line-height:1.6;font-size:14px}a{display:inline-block;background:#10b981;color:#fff;text-decoration:none;font-weight:600;padding:10px 20px;border-radius:999px;font-size:14px}</style></head><body><div class="card"><h1>APK Release Not Ready Yet</h1><p>${guidance}</p><a href="/">Back to Quick Map</a></div></body></html>`
    );
  }
  return res.status(503).json({
    error: "APK release not available yet",
    hint: isMissingToken
      ? "For private GitHub repositories, set GITHUB_TOKEN (Contents: Read) in Vercel Environment Variables."
      : "Run the Build Quick Map Release APK GitHub Action to publish the latest release.",
  });
}

export default async function handler(req, res) {
  if (req.method !== "GET" && req.method !== "HEAD") {
    res.setHeader("Allow", "GET, HEAD");
    return res.status(405).json({ error: "Method not allowed" });
  }

  const repo = resolveRepo();
  const token = (process.env.GITHUB_TOKEN || "").trim();

  if (!repo) {
    return sendUnavailable(req, res, false);
  }

  try {
    const release = await fetchLatestRelease(repo, token);
    if (!release) {
      return sendUnavailable(req, res, !token);
    }

    const assets = Array.isArray(release.assets) ? release.assets : [];
    const apkAsset =
      assets.find((a) => a.name === "QuickMap-release.apk") ||
      assets.find((a) => typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk"));

    if (!apkAsset || !apkAsset.id) {
      return sendUnavailable(req, res, false);
    }

    // For private repos (or whenever GITHUB_TOKEN is set), ask GitHub for the short-lived
    // pre-signed CDN redirect URL so the visitor downloads directly at full speed with no
    // GitHub login and without hitting Vercel's 4.5MB serverless response size limit.
    if (token) {
      const assetRes = await fetch(
        `https://api.github.com/repos/${repo}/releases/assets/${apkAsset.id}`,
        {
          method: "GET",
          headers: {
            Accept: "application/octet-stream",
            Authorization: `Bearer ${token}`,
            "User-Agent": "QuickMap-Landing-APK-Relay/1.0",
            "X-GitHub-Api-Version": "2022-11-28",
          },
          redirect: "manual",
        }
      );

      const signedUrl = assetRes.headers.get("location");
      if (signedUrl && signedUrl.startsWith("https://")) {
        res.setHeader("Cache-Control", "no-store");
        res.writeHead(302, { Location: signedUrl });
        return res.end();
      }
      return sendUnavailable(req, res, false);
    }

    const publicUrl = apkAsset.browser_download_url;
    if (typeof publicUrl === "string" && publicUrl.startsWith("https://")) {
      res.setHeader("Cache-Control", "no-store");
      res.writeHead(302, { Location: publicUrl });
      return res.end();
    }

    return sendUnavailable(req, res, false);
  } catch {
    return sendUnavailable(req, res, false);
  }
}
