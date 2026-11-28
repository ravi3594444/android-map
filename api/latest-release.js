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
    "User-Agent": "QuickMap-Landing-Release-Check/1.0",
    "X-GitHub-Api-Version": "2022-11-28",
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const urls = [
    `https://api.github.com/repos/${repo}/releases/tags/latest`,
    `https://api.github.com/repos/${repo}/releases/latest`,
  ];

  let lastStatus = 404;
  for (const url of urls) {
    const response = await fetch(url, { headers });
    lastStatus = response.status;
    if (response.ok) {
      return { ok: true, status: response.status, data: await response.json() };
    }
    if (response.status === 401 || response.status === 403) {
      return { ok: false, status: response.status, data: null };
    }
  }
  return { ok: false, status: lastStatus, data: null };
}

module.exports = async function handler(req, res) {
  if (req.method !== "GET" && req.method !== "HEAD") {
    res.setHeader("Allow", "GET, HEAD");
    return res.status(405).json({ ready: false, error: "Method not allowed" });
  }

  const repo = resolveRepo();
  const token = (process.env.GITHUB_TOKEN || "").trim();

  if (!repo) {
    res.setHeader("Cache-Control", "no-store");
    return res.status(200).json({
      ready: false,
      downloadUrl: "/api/download-apk",
      statusMessage: "Connect this Vercel project to GitHub or set GITHUB_REPO to enable automatic APK builds.",
    });
  }

  try {
    const result = await fetchLatestRelease(repo, token);
    if (!result.ok || !result.data) {
      res.setHeader("Cache-Control", "s-maxage=30, stale-while-revalidate=60");
      const statusMessage =
        !token && (result.status === 404 || result.status === 401 || result.status === 403)
          ? "Private repository detected — add GITHUB_TOKEN (read-only Contents) in Vercel Environment Variables."
          : "Waiting for the first GitHub Actions Release APK build to finish.";
      return res.status(200).json({
        ready: false,
        downloadUrl: "/api/download-apk",
        statusMessage,
      });
    }

    const release = result.data;
    const assets = Array.isArray(release.assets) ? release.assets : [];
    const apkAsset =
      assets.find((a) => a.name === "QuickMap-release.apk") ||
      assets.find((a) => typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk"));

    if (!apkAsset) {
      res.setHeader("Cache-Control", "s-maxage=30, stale-while-revalidate=60");
      return res.status(200).json({
        ready: false,
        downloadUrl: "/api/download-apk",
        statusMessage: "Release exists, but no APK asset has been uploaded yet.",
      });
    }

    const sizeBytes = Number(apkAsset.size) || 0;
    const sizeMb = sizeBytes > 0 ? `${(sizeBytes / (1024 * 1024)).toFixed(1)} MB` : null;

    res.setHeader("Cache-Control", "s-maxage=60, stale-while-revalidate=120");
    return res.status(200).json({
      ready: true,
      tag: release.tag_name || "latest",
      name: release.name || "Quick Map Latest Release",
      publishedAt: apkAsset.updated_at || release.published_at || null,
      fileName: apkAsset.name,
      sizeBytes,
      sizeMb,
      downloadCount: Number(apkAsset.download_count) || 0,
      downloadUrl: "/api/download-apk",
    });
  } catch {
    res.setHeader("Cache-Control", "no-store");
    return res.status(200).json({
      ready: false,
      downloadUrl: "/api/download-apk",
      statusMessage: "Unable to reach GitHub Releases right now. Try downloading again shortly.",
    });
  }
};
