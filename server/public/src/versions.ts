// The latest app builds, read straight from GitHub's public releases (owner decision 2026-11-14:
// the browser calls GitHub, no server route). No credentials go to GitHub.
const REPO = "Abdalrahman-py/sadad";
const API = `https://api.github.com/repos/${REPO}/releases`;
export const RELEASES_URL = `https://github.com/${REPO}/releases`;

// GitHub allows 60 unauthenticated calls an hour per IP: keep an answer for 10 minutes.
const CACHE_KEY = "sadad.versions";
const CACHE_MS = 10 * 60_000;

export interface Version {
  version: string;
  /** Epoch milliseconds. */
  at: number;
  url: string;
}

export interface Versions {
  /** The customer release (`releases/latest`). */
  client: Version | null;
  /** The team build (`releases/tags/team-latest`). */
  team: Version | null;
}

interface Asset {
  name: string;
  browser_download_url: string;
  updated_at: string;
}

interface Release {
  tag_name: string;
  published_at: string;
  body: string | null;
  assets: Asset[];
}

const isRelease = (json: unknown): json is Release =>
  typeof json === "object" &&
  json !== null &&
  typeof (json as Release).tag_name === "string" &&
  Array.isArray((json as Release).assets);

const apk = (release: Release) => release.assets.find((asset) => asset.name.endsWith(".apk"));

/** Version = the tag without `v`, date = when it was published, link = its `.apk` asset. */
export function parseRelease(json: unknown): Version | null {
  if (!isRelease(json)) return null;
  const asset = apk(json);
  if (!asset) return null;
  return {
    version: json.tag_name.replace(/^v/, ""),
    at: Date.parse(json.published_at),
    url: asset.browser_download_url,
  };
}

/** The team tag is rebuilt in place: the version is in its body, the date on its `.apk` asset. */
export function parseTeam(json: unknown): Version | null {
  if (!isRelease(json)) return null;
  const asset = apk(json);
  const version = json.body?.match(/الإصدار: `([^`]+)`/)?.[1];
  if (!asset || !version) return null;
  return {
    version: version.replace(/-team$/, ""),
    at: Date.parse(asset.updated_at),
    url: asset.browser_download_url,
  };
}

async function get(path: string): Promise<unknown> {
  const response = await fetch(`${API}/${path}`, {
    headers: { Accept: "application/vnd.github+json" },
  });
  if (!response.ok) throw new Error(`GitHub ${response.status}`);
  return response.json();
}

// Storage can throw (private mode, blocked cookies); the panel then just fetches every time.
function cached(): Versions | null {
  try {
    const entry = JSON.parse(localStorage.getItem(CACHE_KEY) ?? "null");
    return entry && Date.now() - entry.at < CACHE_MS ? entry.v : null;
  } catch {
    return null;
  }
}

/** Both channels, from a cache younger than 10 minutes unless `force`; throws when neither answers. */
export async function loadVersions(force = false): Promise<Versions> {
  const hit = force ? null : cached();
  if (hit) return hit;
  const [client, team] = await Promise.allSettled([get("latest"), get("tags/team-latest")]);
  const versions: Versions = {
    client: client.status === "fulfilled" ? parseRelease(client.value) : null,
    team: team.status === "fulfilled" ? parseTeam(team.value) : null,
  };
  if (!versions.client && !versions.team) throw new Error("GitHub releases unavailable");
  try {
    localStorage.setItem(CACHE_KEY, JSON.stringify({ at: Date.now(), v: versions }));
  } catch {
    // Not cached; the next load fetches again.
  }
  return versions;
}
