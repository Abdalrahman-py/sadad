import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { loadVersions, parseRelease, parseTeam } from "../../src/versions";

// Trimmed from the real GitHub responses: only the fields the dashboard reads.
const release = {
  tag_name: "v1.4.2",
  published_at: "2026-11-20T10:00:00Z",
  body: "ملاحظات الإصدار",
  assets: [
    { name: "checksums.txt", browser_download_url: "https://example.test/sums", updated_at: "" },
    {
      name: "sadad-1.4.2.apk",
      browser_download_url:
        "https://github.com/Abdalrahman-py/sadad/releases/download/v1.4.2/sadad-1.4.2.apk",
      updated_at: "2026-11-20T10:05:00Z",
    },
  ],
};

const team = {
  tag_name: "team-latest",
  published_at: "2026-10-01T00:00:00Z",
  body: "بناء الفريق من فرع dev.\n\nالإصدار: `dev-136-04562fe-team`\n",
  assets: [
    {
      name: "sadad-team.apk",
      browser_download_url:
        "https://github.com/Abdalrahman-py/sadad/releases/download/team-latest/sadad-team.apk",
      updated_at: "2026-11-29T18:30:00Z",
    },
  ],
};

const ok = (body: unknown) => new Response(JSON.stringify(body), { status: 200 });

function stubGitHub() {
  const fetch = vi.fn(async (url: string) => ok(url.endsWith("/releases/latest") ? release : team));
  vi.stubGlobal("fetch", fetch);
  return fetch;
}

beforeEach(() => localStorage.clear());
afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

describe("parsing", () => {
  it("reads the customer release: tag without v, published date, the .apk link", () => {
    expect(parseRelease(release)).toEqual({
      version: "1.4.2",
      at: Date.parse("2026-11-20T10:00:00Z"),
      url: "https://github.com/Abdalrahman-py/sadad/releases/download/v1.4.2/sadad-1.4.2.apk",
    });
  });

  it("reads the team build: version from the body without -team, the asset's date and link", () => {
    expect(parseTeam(team)).toEqual({
      version: "dev-136-04562fe",
      at: Date.parse("2026-11-29T18:30:00Z"),
      url: "https://github.com/Abdalrahman-py/sadad/releases/download/team-latest/sadad-team.apk",
    });
  });

  it("gives null for a release with no .apk asset", () => {
    expect(parseRelease({ ...release, assets: [release.assets[0]] })).toBeNull();
    expect(parseTeam({ ...team, assets: [] })).toBeNull();
  });

  it("gives null for a team body without the version line", () => {
    expect(parseTeam({ ...team, body: "بناء جديد" })).toBeNull();
  });

  it("gives null for a response that is not a release", () => {
    expect(parseRelease({ message: "API rate limit exceeded" })).toBeNull();
    expect(parseTeam(null)).toBeNull();
  });
});

describe("loading", () => {
  it("fetches both channels without credentials and returns them", async () => {
    const fetch = stubGitHub();
    const versions = await loadVersions();
    expect(versions.client?.version).toBe("1.4.2");
    expect(versions.team?.version).toBe("dev-136-04562fe");
    expect(fetch.mock.calls.map(([url]) => url).sort()).toEqual([
      "https://api.github.com/repos/Abdalrahman-py/sadad/releases/latest",
      "https://api.github.com/repos/Abdalrahman-py/sadad/releases/tags/team-latest",
    ]);
    for (const call of fetch.mock.calls as unknown as [string, RequestInit][]) {
      expect(JSON.stringify(call[1]?.headers ?? {})).not.toMatch(/authorization/i);
    }
  });

  it("returns a cached answer younger than 10 minutes without a fetch", async () => {
    vi.useFakeTimers({ now: Date.parse("2026-12-01T10:00:00Z"), toFake: ["Date"] });
    stubGitHub();
    await loadVersions();
    const fetch = stubGitHub();
    vi.setSystemTime(Date.parse("2026-12-01T10:09:00Z"));
    expect((await loadVersions()).client?.version).toBe("1.4.2");
    expect(fetch).not.toHaveBeenCalled();
  });

  it("fetches again when the cache is older than 10 minutes", async () => {
    vi.useFakeTimers({ now: Date.parse("2026-12-01T10:00:00Z"), toFake: ["Date"] });
    stubGitHub();
    await loadVersions();
    const fetch = stubGitHub();
    vi.setSystemTime(Date.parse("2026-12-01T10:11:00Z"));
    await loadVersions();
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it("fetches again when forced, even with a fresh cache", async () => {
    stubGitHub();
    await loadVersions();
    const fetch = stubGitHub();
    await loadVersions(true);
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it("still returns the fetched answer when localStorage throws", async () => {
    vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
      throw new Error("SecurityError");
    });
    vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
      throw new Error("QuotaExceededError");
    });
    stubGitHub();
    expect((await loadVersions()).team?.version).toBe("dev-136-04562fe");
  });

  it("keeps the channel that answered when the other fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (url: string) =>
        url.endsWith("/releases/latest") ? new Response("{}", { status: 403 }) : ok(team),
      ),
    );
    const versions = await loadVersions();
    expect(versions.client).toBeNull();
    expect(versions.team?.version).toBe("dev-136-04562fe");
  });

  it("throws, and caches nothing, when neither channel answers", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        throw new TypeError("Failed to fetch");
      }),
    );
    await expect(loadVersions()).rejects.toThrow();
    const fetch = stubGitHub();
    await loadVersions();
    expect(fetch).toHaveBeenCalledTimes(2);
  });
});
