type NativeBridge = {
  encodeUtf8(text: string): Int8Array;
  decodeUtf8(bytes: Int8Array): string;
  decodeBase64(text: string): Int8Array;
  hmac(hash: string, key: Int8Array, data: Int8Array): Int8Array;
  request(url: string, headers: string, body: Int8Array, method: string): Promise<string>;
  downloadAudio(): Promise<string>;
  readAudioChunk(index: number): Int8Array;
  sleep(milliseconds: number): Promise<void>;
  progress(state: string, remainingTime: number, completed?: number, total?: number, detail?: string, retryAfterSeconds?: number): void;
  log(message: string): void;
};

export const native = (globalThis as unknown as { VotNative: NativeBridge }).VotNative;

export function signedBytes(bytes: ArrayBufferView | ArrayBuffer): Int8Array {
  const view = bytes instanceof ArrayBuffer
    ? new Uint8Array(bytes)
    : new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  return new Int8Array(view);
}

class AndroidTextEncoder {
  encode(text = ""): Uint8Array {
    const bytes = native.encodeUtf8(String(text));
    return new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  }
}

class AndroidTextDecoder {
  decode(bytes: ArrayBufferView | ArrayBuffer = new Uint8Array()): string {
    return native.decodeUtf8(signedBytes(bytes));
  }
}

class AndroidBlob {
  readonly bytes: Uint8Array;

  constructor(parts: Array<ArrayBufferView | ArrayBuffer | string>) {
    const buffers = parts.map((part) =>
      typeof part === "string"
        ? new AndroidTextEncoder().encode(part)
        : new Uint8Array(signedBytes(part)),
    );
    this.bytes = new Uint8Array(buffers.reduce((size, part) => size + part.length, 0));
    let offset = 0;
    for (const part of buffers) {
      this.bytes.set(part, offset);
      offset += part.length;
    }
  }
}

Object.assign(globalThis, {
  TextEncoder: AndroidTextEncoder,
  TextDecoder: AndroidTextDecoder,
  Blob: AndroidBlob,
  crypto: {
    subtle: {
      async importKey(_format: string, key: Uint8Array, algorithm: { hash: { name: string } }) {
        return { key, hash: algorithm.hash.name };
      },
      async sign(_algorithm: string, key: { key: Uint8Array; hash: string }, data: ArrayBuffer) {
        const result = native.hmac(key.hash, signedBytes(key.key), signedBytes(data));
        return result.buffer.slice(result.byteOffset, result.byteOffset + result.byteLength);
      },
    },
  },
  console: Object.fromEntries(
    ["log", "info", "warn", "error", "debug"].map((level) => [
      level,
      (...values: unknown[]) => native.log(values.map((value) =>
        typeof value === "string" ? value.replace(/OAuth\s+[^\s"']+/g, "OAuth [redacted]")
          : JSON.stringify(value, (key, item) => /token|authorization|secret|code_verifier/i.test(key) ? "[redacted]" : item),
      ).join(" ")),
    ]),
  ),
});

export async function androidFetch(url: string, options: RequestInit = {}): Promise<Response> {
  const body = options.body as unknown;
  const bytes = body instanceof AndroidBlob
    ? body.bytes
    : typeof body === "string"
      ? new AndroidTextEncoder().encode(body)
      : new Uint8Array();
  const result = JSON.parse(await native.request(
    url,
    JSON.stringify(options.headers ?? {}),
    signedBytes(bytes),
    options.method ?? "POST",
  ));
  const data = native.decodeBase64(result.body);
  const response = {
    status: result.status,
    headers: { entries: () => Object.entries(result.headers) },
    clone: () => response,
    arrayBuffer: async () => data.buffer.slice(data.byteOffset, data.byteOffset + data.byteLength),
    text: async () => native.decodeUtf8(data),
    json: async () => JSON.parse(native.decodeUtf8(data)),
  };
  return response as unknown as Response;
}

