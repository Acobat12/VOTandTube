// Page identity is deliberately independent of the player's current media URL.
export function normalizeCccUrl(input: string): string | null {
  const match = /^https:\/\/media\.ccc\.de(?::443)?\/v\/([a-z0-9][a-z0-9_-]*)\/?(?:[?#].*)?$/i.exec(input);
  return match ? `https://media.ccc.de/v/${match[1]}` : null;
}

export class CccHelper {
  static getVideoData(pageUrl: string, duration?: number, title?: string) {
    const url = normalizeCccUrl(pageUrl);
    return url ? { host: "custom" as const, url, videoId: url, duration, title, isStream: false } : null;
  }
}
