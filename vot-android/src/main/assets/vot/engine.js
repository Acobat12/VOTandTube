var VotAndroid = (function(exports) {
	Object.defineProperty(exports, Symbol.toStringTag, { value: "Module" });
	//#region \0@oxc-project+runtime@0.139.0/helpers/esm/typeof.js
	function _typeof(o) {
		"@babel/helpers - typeof";
		return _typeof = "function" == typeof Symbol && "symbol" == typeof Symbol.iterator ? function(o) {
			return typeof o;
		} : function(o) {
			return o && "function" == typeof Symbol && o.constructor === Symbol && o !== Symbol.prototype ? "symbol" : typeof o;
		}, _typeof(o);
	}
	//#endregion
	//#region \0@oxc-project+runtime@0.139.0/helpers/esm/toPrimitive.js
	function toPrimitive(t, r) {
		if ("object" != _typeof(t) || !t) return t;
		var e = t[Symbol.toPrimitive];
		if (void 0 !== e) {
			var i = e.call(t, r || "default");
			if ("object" != _typeof(i)) return i;
			throw new TypeError("@@toPrimitive must return a primitive value.");
		}
		return ("string" === r ? String : Number)(t);
	}
	//#endregion
	//#region \0@oxc-project+runtime@0.139.0/helpers/esm/toPropertyKey.js
	function toPropertyKey(t) {
		var i = toPrimitive(t, "string");
		return "symbol" == _typeof(i) ? i : i + "";
	}
	//#endregion
	//#region \0@oxc-project+runtime@0.139.0/helpers/esm/defineProperty.js
	function _defineProperty(e, r, t) {
		return (r = toPropertyKey(r)) in e ? Object.defineProperty(e, r, {
			value: t,
			enumerable: !0,
			configurable: !0,
			writable: !0
		}) : e[r] = t, e;
	}
	//#endregion
	//#region src/runtime/android/platform.ts
	var native = globalThis.VotNative;
	function signedBytes(bytes) {
		const view = bytes instanceof ArrayBuffer ? new Uint8Array(bytes) : new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength);
		return new Int8Array(view);
	}
	var AndroidTextEncoder = class {
		encode(text = "") {
			const bytes = native.encodeUtf8(String(text));
			return new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength);
		}
	};
	var AndroidTextDecoder = class {
		decode(bytes = /* @__PURE__ */ new Uint8Array()) {
			return native.decodeUtf8(signedBytes(bytes));
		}
	};
	var AndroidBlob = class {
		constructor(parts) {
			_defineProperty(this, "bytes", void 0);
			const buffers = parts.map((part) => typeof part === "string" ? new AndroidTextEncoder().encode(part) : new Uint8Array(signedBytes(part)));
			this.bytes = new Uint8Array(buffers.reduce((size, part) => size + part.length, 0));
			let offset = 0;
			for (const part of buffers) {
				this.bytes.set(part, offset);
				offset += part.length;
			}
		}
	};
	Object.assign(globalThis, {
		TextEncoder: AndroidTextEncoder,
		TextDecoder: AndroidTextDecoder,
		Blob: AndroidBlob,
		crypto: { subtle: {
			async importKey(_format, key, algorithm) {
				return {
					key,
					hash: algorithm.hash.name
				};
			},
			async sign(_algorithm, key, data) {
				const result = native.hmac(key.hash, signedBytes(key.key), signedBytes(data));
				return result.buffer.slice(result.byteOffset, result.byteOffset + result.byteLength);
			}
		} },
		console: Object.fromEntries([
			"log",
			"info",
			"warn",
			"error",
			"debug"
		].map((level) => [level, (...values) => native.log(values.map((value) => typeof value === "string" ? value.replace(/OAuth\s+[^\s"']+/g, "OAuth [redacted]") : JSON.stringify(value, (key, item) => /token|authorization|secret|code_verifier/i.test(key) ? "[redacted]" : item)).join(" "))]))
	});
	async function androidFetch(url, options = {}) {
		const body = options.body;
		const bytes = body instanceof AndroidBlob ? body.bytes : typeof body === "string" ? new AndroidTextEncoder().encode(body) : /* @__PURE__ */ new Uint8Array();
		const result = JSON.parse(await native.request(url, JSON.stringify(options.headers ?? {}), signedBytes(bytes), options.method ?? "POST"));
		const data = native.decodeBase64(result.body);
		const response = {
			status: result.status,
			headers: { entries: () => Object.entries(result.headers) },
			clone: () => response,
			arrayBuffer: async () => data.buffer.slice(data.byteOffset, data.byteOffset + data.byteLength),
			text: async () => native.decodeUtf8(data),
			json: async () => JSON.parse(native.decodeUtf8(data))
		};
		return response;
	}
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/shared/dist/data/config.js
	var config_default$1 = {
		"host": "api.browser.yandex.ru",
		"hostVOT": "vot.toil.cc/v1",
		"hostWorker": "vot-worker.toil.cc",
		"mediaProxy": "media-proxy.transly.eu.cc",
		"userAgent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 YaBrowser/26.6.0.0 Safari/537.36",
		"componentVersion": "26.6.0.1831",
		"hmac": "bt8xH3VOlb4mqf0nqAibnDOoiPlXsisf",
		"defaultDuration": 310,
		"minChunkSize": 5295308,
		"loggerLevel": 1,
		"version": "2.4.18"
	};
	//#endregion
	//#region src/shims/votSharedConfig.ts
	var yandexBrowserComponentVersion = "26.8.1.1024";
	var yandexBrowserMajorMinorVersion = "26.8";
	var chromiumUserAgentVersion = "150.0.0.0";
	var chromiumFullVersion = "150.0.7871.1024";
	function normalizeUserAgent(rawUserAgent, browserVersion) {
		return String(rawUserAgent || "").replace(/Chrome\/[\d.]+/i, `Chrome/${chromiumUserAgentVersion}`).replace(/YaBrowser\/[\d.]+/i, `YaBrowser/${browserVersion}`);
	}
	var normalizedBrowserUserAgent = normalizeUserAgent(String(config_default$1.userAgent || ""), yandexBrowserComponentVersion);
	var config = {
		...config_default$1,
		componentVersion: yandexBrowserComponentVersion,
		userAgent: normalizedBrowserUserAgent
	};
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@bufbuild/protobuf/dist/esm/wire/varint.js
	/**
	* Read a 64 bit varint as two JS numbers.
	*
	* Returns tuple:
	* [0]: low bits
	* [1]: high bits
	*
	* Copyright 2008 Google Inc.  All rights reserved.
	*
	* See https://github.com/protocolbuffers/protobuf/blob/8a71927d74a4ce34efe2d8769fda198f52d20d12/js/experimental/runtime/kernel/buffer_decoder.js#L175
	*/
	function varint64read() {
		let lowBits = 0;
		let highBits = 0;
		for (let shift = 0; shift < 28; shift += 7) {
			let b = this.buf[this.pos++];
			lowBits |= (b & 127) << shift;
			if ((b & 128) == 0) {
				this.assertBounds();
				return [lowBits, highBits];
			}
		}
		let middleByte = this.buf[this.pos++];
		lowBits |= (middleByte & 15) << 28;
		highBits = (middleByte & 112) >> 4;
		if ((middleByte & 128) == 0) {
			this.assertBounds();
			return [lowBits, highBits];
		}
		for (let shift = 3; shift <= 31; shift += 7) {
			let b = this.buf[this.pos++];
			highBits |= (b & 127) << shift;
			if ((b & 128) == 0) {
				this.assertBounds();
				return [lowBits, highBits];
			}
		}
		throw new Error("invalid varint");
	}
	/**
	* Write a 64 bit varint, given as two JS numbers, to the given bytes array.
	*
	* Copyright 2008 Google Inc.  All rights reserved.
	*
	* See https://github.com/protocolbuffers/protobuf/blob/8a71927d74a4ce34efe2d8769fda198f52d20d12/js/experimental/runtime/kernel/writer.js#L344
	*/
	function varint64write(lo, hi, bytes) {
		for (let i = 0; i < 28; i = i + 7) {
			const shift = lo >>> i;
			const hasNext = !(shift >>> 7 == 0 && hi == 0);
			const byte = (hasNext ? shift | 128 : shift) & 255;
			bytes.push(byte);
			if (!hasNext) return;
		}
		const splitBits = lo >>> 28 & 15 | (hi & 7) << 4;
		const hasMoreBits = !(hi >> 3 == 0);
		bytes.push((hasMoreBits ? splitBits | 128 : splitBits) & 255);
		if (!hasMoreBits) return;
		for (let i = 3; i < 31; i = i + 7) {
			const shift = hi >>> i;
			const hasNext = !(shift >>> 7 == 0);
			const byte = (hasNext ? shift | 128 : shift) & 255;
			bytes.push(byte);
			if (!hasNext) return;
		}
		bytes.push(hi >>> 31 & 1);
	}
	var TWO_PWR_32_DBL = 4294967296;
	/**
	* Parse decimal string of 64 bit integer value as two JS numbers.
	*
	* Copyright 2008 Google Inc.  All rights reserved.
	*
	* See https://github.com/protocolbuffers/protobuf-javascript/blob/a428c58273abad07c66071d9753bc4d1289de426/experimental/runtime/int64.js#L10
	*/
	function int64FromString(dec) {
		const minus = dec[0] === "-";
		if (minus) dec = dec.slice(1);
		const base = 1e6;
		let lowBits = 0;
		let highBits = 0;
		function add1e6digit(begin, end) {
			const digit1e6 = Number(dec.slice(begin, end));
			highBits *= base;
			lowBits = lowBits * base + digit1e6;
			if (lowBits >= TWO_PWR_32_DBL) {
				highBits = highBits + (lowBits / TWO_PWR_32_DBL | 0);
				lowBits = lowBits % TWO_PWR_32_DBL;
			}
		}
		add1e6digit(-24, -18);
		add1e6digit(-18, -12);
		add1e6digit(-12, -6);
		add1e6digit(-6);
		return minus ? negate(lowBits, highBits) : newBits(lowBits, highBits);
	}
	/**
	* Losslessly converts a 64-bit signed integer in 32:32 split representation
	* into a decimal string.
	*
	* Copyright 2008 Google Inc.  All rights reserved.
	*
	* See https://github.com/protocolbuffers/protobuf-javascript/blob/a428c58273abad07c66071d9753bc4d1289de426/experimental/runtime/int64.js#L10
	*/
	function int64ToString(lo, hi) {
		let bits = newBits(lo, hi);
		const negative = bits.hi & 2147483648;
		if (negative) bits = negate(bits.lo, bits.hi);
		const result = uInt64ToString(bits.lo, bits.hi);
		return negative ? "-" + result : result;
	}
	/**
	* Losslessly converts a 64-bit unsigned integer in 32:32 split representation
	* into a decimal string.
	*
	* Copyright 2008 Google Inc.  All rights reserved.
	*
	* See https://github.com/protocolbuffers/protobuf-javascript/blob/a428c58273abad07c66071d9753bc4d1289de426/experimental/runtime/int64.js#L10
	*/
	function uInt64ToString(lo, hi) {
		({lo, hi} = toUnsigned(lo, hi));
		if (hi <= 2097151) return String(TWO_PWR_32_DBL * hi + lo);
		const low = lo & 16777215;
		const mid = (lo >>> 24 | hi << 8) & 16777215;
		const high = hi >> 16 & 65535;
		let digitA = low + mid * 6777216 + high * 6710656;
		let digitB = mid + high * 8147497;
		let digitC = high * 2;
		const base = 1e7;
		if (digitA >= base) {
			digitB += Math.floor(digitA / base);
			digitA %= base;
		}
		if (digitB >= base) {
			digitC += Math.floor(digitB / base);
			digitB %= base;
		}
		return digitC.toString() + decimalFrom1e7WithLeadingZeros(digitB) + decimalFrom1e7WithLeadingZeros(digitA);
	}
	function toUnsigned(lo, hi) {
		return {
			lo: lo >>> 0,
			hi: hi >>> 0
		};
	}
	function newBits(lo, hi) {
		return {
			lo: lo | 0,
			hi: hi | 0
		};
	}
	/**
	* Returns two's compliment negation of input.
	* @see https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Operators/Bitwise_Operators#Signed_32-bit_integers
	*/
	function negate(lowBits, highBits) {
		highBits = ~highBits;
		if (lowBits) lowBits = ~lowBits + 1;
		else highBits += 1;
		return newBits(lowBits, highBits);
	}
	/**
	* Returns decimal representation of digit1e7 with leading zeros.
	*/
	var decimalFrom1e7WithLeadingZeros = (digit1e7) => {
		const partial = String(digit1e7);
		return "0000000".slice(partial.length) + partial;
	};
	/**
	* Write a 32 bit varint, signed or unsigned. Same as `varint64write(0, value, bytes)`
	*
	* Copyright 2008 Google Inc.  All rights reserved.
	*
	* See https://github.com/protocolbuffers/protobuf/blob/1b18833f4f2a2f681f4e4a25cdf3b0a43115ec26/js/binary/encoder.js#L144
	*/
	function varint32write(value, bytes) {
		if (value >= 0) {
			while (value > 127) {
				bytes.push(value & 127 | 128);
				value = value >>> 7;
			}
			bytes.push(value);
		} else {
			for (let i = 0; i < 9; i++) {
				bytes.push(value & 127 | 128);
				value = value >> 7;
			}
			bytes.push(1);
		}
	}
	/**
	* Read an unsigned 32 bit varint.
	*
	* See https://github.com/protocolbuffers/protobuf/blob/8a71927d74a4ce34efe2d8769fda198f52d20d12/js/experimental/runtime/kernel/buffer_decoder.js#L220
	*/
	function varint32read() {
		let b = this.buf[this.pos++];
		let result = b & 127;
		if ((b & 128) == 0) {
			this.assertBounds();
			return result;
		}
		b = this.buf[this.pos++];
		result |= (b & 127) << 7;
		if ((b & 128) == 0) {
			this.assertBounds();
			return result;
		}
		b = this.buf[this.pos++];
		result |= (b & 127) << 14;
		if ((b & 128) == 0) {
			this.assertBounds();
			return result;
		}
		b = this.buf[this.pos++];
		result |= (b & 127) << 21;
		if ((b & 128) == 0) {
			this.assertBounds();
			return result;
		}
		b = this.buf[this.pos++];
		result |= (b & 15) << 28;
		for (let readBytes = 5; (b & 128) !== 0 && readBytes < 10; readBytes++) b = this.buf[this.pos++];
		if ((b & 128) != 0) throw new Error("invalid varint");
		this.assertBounds();
		return result >>> 0;
	}
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@bufbuild/protobuf/dist/esm/proto-int64.js
	/**
	* Int64Support for the current environment.
	*/
	var protoInt64 = /*@__PURE__*/ makeInt64Support();
	function makeInt64Support() {
		const dv = /* @__PURE__ */ new DataView(/* @__PURE__ */ new ArrayBuffer(8));
		if (typeof BigInt === "function" && typeof dv.getBigInt64 === "function" && typeof dv.getBigUint64 === "function" && typeof dv.setBigInt64 === "function" && typeof dv.setBigUint64 === "function" && (!!globalThis.Deno || typeof process != "object" || typeof process.env != "object" || process.env.BUF_BIGINT_DISABLE !== "1")) {
			const MIN = BigInt("-9223372036854775808");
			const MAX = BigInt("9223372036854775807");
			const UMIN = BigInt("0");
			const UMAX = BigInt("18446744073709551615");
			return {
				zero: BigInt(0),
				supported: true,
				parse(value) {
					const bi = typeof value == "bigint" ? value : BigInt(value);
					if (bi > MAX || bi < MIN) throw new Error(`invalid int64: ${value}`);
					return bi;
				},
				uParse(value) {
					const bi = typeof value == "bigint" ? value : BigInt(value);
					if (bi > UMAX || bi < UMIN) throw new Error(`invalid uint64: ${value}`);
					return bi;
				},
				enc(value) {
					dv.setBigInt64(0, this.parse(value), true);
					return {
						lo: dv.getInt32(0, true),
						hi: dv.getInt32(4, true)
					};
				},
				uEnc(value) {
					dv.setBigInt64(0, this.uParse(value), true);
					return {
						lo: dv.getInt32(0, true),
						hi: dv.getInt32(4, true)
					};
				},
				dec(lo, hi) {
					dv.setInt32(0, lo, true);
					dv.setInt32(4, hi, true);
					return dv.getBigInt64(0, true);
				},
				uDec(lo, hi) {
					dv.setInt32(0, lo, true);
					dv.setInt32(4, hi, true);
					return dv.getBigUint64(0, true);
				}
			};
		}
		return {
			zero: "0",
			supported: false,
			parse(value) {
				if (typeof value != "string") value = value.toString();
				assertInt64String(value);
				return value;
			},
			uParse(value) {
				if (typeof value != "string") value = value.toString();
				assertUInt64String(value);
				return value;
			},
			enc(value) {
				if (typeof value != "string") value = value.toString();
				assertInt64String(value);
				return int64FromString(value);
			},
			uEnc(value) {
				if (typeof value != "string") value = value.toString();
				assertUInt64String(value);
				return int64FromString(value);
			},
			dec(lo, hi) {
				return int64ToString(lo, hi);
			},
			uDec(lo, hi) {
				return uInt64ToString(lo, hi);
			}
		};
	}
	function assertInt64String(value) {
		if (!/^-?[0-9]+$/.test(value)) throw new Error("invalid int64: " + value);
	}
	function assertUInt64String(value) {
		if (!/^[0-9]+$/.test(value)) throw new Error("invalid uint64: " + value);
	}
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@bufbuild/protobuf/dist/esm/wire/text-encoding.js
	var symbol = Symbol.for("@bufbuild/protobuf/text-encoding");
	function getTextEncoding() {
		if (globalThis[symbol] == void 0) {
			const te = new globalThis.TextEncoder();
			const td = new globalThis.TextDecoder();
			globalThis[symbol] = {
				encodeUtf8(text) {
					return te.encode(text);
				},
				decodeUtf8(bytes) {
					return td.decode(bytes);
				},
				checkUtf8(text) {
					try {
						return true;
					} catch (_) {
						return false;
					}
				}
			};
		}
		return globalThis[symbol];
	}
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@bufbuild/protobuf/dist/esm/wire/binary-encoding.js
	/**
	* Protobuf binary format wire types.
	*
	* A wire type provides just enough information to find the length of the
	* following value.
	*
	* See https://developers.google.com/protocol-buffers/docs/encoding#structure
	*/
	var WireType;
	(function(WireType) {
		/**
		* Used for int32, int64, uint32, uint64, sint32, sint64, bool, enum
		*/
		WireType[WireType["Varint"] = 0] = "Varint";
		/**
		* Used for fixed64, sfixed64, double.
		* Always 8 bytes with little-endian byte order.
		*/
		WireType[WireType["Bit64"] = 1] = "Bit64";
		/**
		* Used for string, bytes, embedded messages, packed repeated fields
		*
		* Only repeated numeric types (types which use the varint, 32-bit,
		* or 64-bit wire types) can be packed. In proto3, such fields are
		* packed by default.
		*/
		WireType[WireType["LengthDelimited"] = 2] = "LengthDelimited";
		/**
		* Start of a tag-delimited aggregate, such as a proto2 group, or a message
		* in editions with message_encoding = DELIMITED.
		*/
		WireType[WireType["StartGroup"] = 3] = "StartGroup";
		/**
		* End of a tag-delimited aggregate.
		*/
		WireType[WireType["EndGroup"] = 4] = "EndGroup";
		/**
		* Used for fixed32, sfixed32, float.
		* Always 4 bytes with little-endian byte order.
		*/
		WireType[WireType["Bit32"] = 5] = "Bit32";
	})(WireType || (WireType = {}));
	var BinaryWriter = class {
		constructor(encodeUtf8 = getTextEncoding().encodeUtf8) {
			this.encodeUtf8 = encodeUtf8;
			/**
			* Previous fork states.
			*/
			this.stack = [];
			this.chunks = [];
			this.buf = [];
		}
		/**
		* Return all bytes written and reset this writer.
		*/
		finish() {
			if (this.buf.length) {
				this.chunks.push(new Uint8Array(this.buf));
				this.buf = [];
			}
			let len = 0;
			for (let i = 0; i < this.chunks.length; i++) len += this.chunks[i].length;
			let bytes = new Uint8Array(len);
			let offset = 0;
			for (let i = 0; i < this.chunks.length; i++) {
				bytes.set(this.chunks[i], offset);
				offset += this.chunks[i].length;
			}
			this.chunks = [];
			return bytes;
		}
		/**
		* Start a new fork for length-delimited data like a message
		* or a packed repeated field.
		*
		* Must be joined later with `join()`.
		*/
		fork() {
			this.stack.push({
				chunks: this.chunks,
				buf: this.buf
			});
			this.chunks = [];
			this.buf = [];
			return this;
		}
		/**
		* Join the last fork. Write its length and bytes, then
		* return to the previous state.
		*/
		join() {
			let chunk = this.finish();
			let prev = this.stack.pop();
			if (!prev) throw new Error("invalid state, fork stack empty");
			this.chunks = prev.chunks;
			this.buf = prev.buf;
			this.uint32(chunk.byteLength);
			return this.raw(chunk);
		}
		/**
		* Writes a tag (field number and wire type).
		*
		* Equivalent to `uint32( (fieldNo << 3 | type) >>> 0 )`.
		*
		* Generated code should compute the tag ahead of time and call `uint32()`.
		*/
		tag(fieldNo, type) {
			return this.uint32((fieldNo << 3 | type) >>> 0);
		}
		/**
		* Write a chunk of raw bytes.
		*/
		raw(chunk) {
			if (this.buf.length) {
				this.chunks.push(new Uint8Array(this.buf));
				this.buf = [];
			}
			this.chunks.push(chunk);
			return this;
		}
		/**
		* Write a `uint32` value, an unsigned 32 bit varint.
		*/
		uint32(value) {
			assertUInt32(value);
			while (value > 127) {
				this.buf.push(value & 127 | 128);
				value = value >>> 7;
			}
			this.buf.push(value);
			return this;
		}
		/**
		* Write a `int32` value, a signed 32 bit varint.
		*/
		int32(value) {
			assertInt32(value);
			varint32write(value, this.buf);
			return this;
		}
		/**
		* Write a `bool` value, a variant.
		*/
		bool(value) {
			this.buf.push(value ? 1 : 0);
			return this;
		}
		/**
		* Write a `bytes` value, length-delimited arbitrary data.
		*/
		bytes(value) {
			this.uint32(value.byteLength);
			return this.raw(value);
		}
		/**
		* Write a `string` value, length-delimited data converted to UTF-8 text.
		*/
		string(value) {
			let chunk = this.encodeUtf8(value);
			this.uint32(chunk.byteLength);
			return this.raw(chunk);
		}
		/**
		* Write a `float` value, 32-bit floating point number.
		*/
		float(value) {
			assertFloat32(value);
			let chunk = /* @__PURE__ */ new Uint8Array(4);
			new DataView(chunk.buffer).setFloat32(0, value, true);
			return this.raw(chunk);
		}
		/**
		* Write a `double` value, a 64-bit floating point number.
		*/
		double(value) {
			let chunk = /* @__PURE__ */ new Uint8Array(8);
			new DataView(chunk.buffer).setFloat64(0, value, true);
			return this.raw(chunk);
		}
		/**
		* Write a `fixed32` value, an unsigned, fixed-length 32-bit integer.
		*/
		fixed32(value) {
			assertUInt32(value);
			let chunk = /* @__PURE__ */ new Uint8Array(4);
			new DataView(chunk.buffer).setUint32(0, value, true);
			return this.raw(chunk);
		}
		/**
		* Write a `sfixed32` value, a signed, fixed-length 32-bit integer.
		*/
		sfixed32(value) {
			assertInt32(value);
			let chunk = /* @__PURE__ */ new Uint8Array(4);
			new DataView(chunk.buffer).setInt32(0, value, true);
			return this.raw(chunk);
		}
		/**
		* Write a `sint32` value, a signed, zigzag-encoded 32-bit varint.
		*/
		sint32(value) {
			assertInt32(value);
			value = (value << 1 ^ value >> 31) >>> 0;
			varint32write(value, this.buf);
			return this;
		}
		/**
		* Write a `fixed64` value, a signed, fixed-length 64-bit integer.
		*/
		sfixed64(value) {
			let chunk = /* @__PURE__ */ new Uint8Array(8), view = new DataView(chunk.buffer), tc = protoInt64.enc(value);
			view.setInt32(0, tc.lo, true);
			view.setInt32(4, tc.hi, true);
			return this.raw(chunk);
		}
		/**
		* Write a `fixed64` value, an unsigned, fixed-length 64 bit integer.
		*/
		fixed64(value) {
			let chunk = /* @__PURE__ */ new Uint8Array(8), view = new DataView(chunk.buffer), tc = protoInt64.uEnc(value);
			view.setInt32(0, tc.lo, true);
			view.setInt32(4, tc.hi, true);
			return this.raw(chunk);
		}
		/**
		* Write a `int64` value, a signed 64-bit varint.
		*/
		int64(value) {
			let tc = protoInt64.enc(value);
			varint64write(tc.lo, tc.hi, this.buf);
			return this;
		}
		/**
		* Write a `sint64` value, a signed, zig-zag-encoded 64-bit varint.
		*/
		sint64(value) {
			const tc = protoInt64.enc(value), sign = tc.hi >> 31;
			varint64write(tc.lo << 1 ^ sign, (tc.hi << 1 | tc.lo >>> 31) ^ sign, this.buf);
			return this;
		}
		/**
		* Write a `uint64` value, an unsigned 64-bit varint.
		*/
		uint64(value) {
			const tc = protoInt64.uEnc(value);
			varint64write(tc.lo, tc.hi, this.buf);
			return this;
		}
	};
	var BinaryReader = class {
		constructor(buf, decodeUtf8 = getTextEncoding().decodeUtf8) {
			this.decodeUtf8 = decodeUtf8;
			this.varint64 = varint64read;
			/**
			* Read a `uint32` field, an unsigned 32 bit varint.
			*/
			this.uint32 = varint32read;
			this.buf = buf;
			this.len = buf.length;
			this.pos = 0;
			this.view = new DataView(buf.buffer, buf.byteOffset, buf.byteLength);
		}
		/**
		* Reads a tag - field number and wire type.
		*/
		tag() {
			let tag = this.uint32(), fieldNo = tag >>> 3, wireType = tag & 7;
			if (fieldNo <= 0 || wireType < 0 || wireType > 5) throw new Error("illegal tag: field no " + fieldNo + " wire type " + wireType);
			return [fieldNo, wireType];
		}
		/**
		* Skip one element and return the skipped data.
		*
		* When skipping StartGroup, provide the tags field number to check for
		* matching field number in the EndGroup tag.
		*/
		skip(wireType, fieldNo) {
			let start = this.pos;
			switch (wireType) {
				case WireType.Varint:
					while (this.buf[this.pos++] & 128);
					break;
				case WireType.Bit64: this.pos += 4;
				case WireType.Bit32:
					this.pos += 4;
					break;
				case WireType.LengthDelimited:
					let len = this.uint32();
					this.pos += len;
					break;
				case WireType.StartGroup:
					for (;;) {
						const [fn, wt] = this.tag();
						if (wt === WireType.EndGroup) {
							if (fieldNo !== void 0 && fn !== fieldNo) throw new Error("invalid end group tag");
							break;
						}
						this.skip(wt, fn);
					}
					break;
				default: throw new Error("cant skip wire type " + wireType);
			}
			this.assertBounds();
			return this.buf.subarray(start, this.pos);
		}
		/**
		* Throws error if position in byte array is out of range.
		*/
		assertBounds() {
			if (this.pos > this.len) throw new RangeError("premature EOF");
		}
		/**
		* Read a `int32` field, a signed 32 bit varint.
		*/
		int32() {
			return this.uint32() | 0;
		}
		/**
		* Read a `sint32` field, a signed, zigzag-encoded 32-bit varint.
		*/
		sint32() {
			let zze = this.uint32();
			return zze >>> 1 ^ -(zze & 1);
		}
		/**
		* Read a `int64` field, a signed 64-bit varint.
		*/
		int64() {
			return protoInt64.dec(...this.varint64());
		}
		/**
		* Read a `uint64` field, an unsigned 64-bit varint.
		*/
		uint64() {
			return protoInt64.uDec(...this.varint64());
		}
		/**
		* Read a `sint64` field, a signed, zig-zag-encoded 64-bit varint.
		*/
		sint64() {
			let [lo, hi] = this.varint64();
			let s = -(lo & 1);
			lo = (lo >>> 1 | (hi & 1) << 31) ^ s;
			hi = hi >>> 1 ^ s;
			return protoInt64.dec(lo, hi);
		}
		/**
		* Read a `bool` field, a variant.
		*/
		bool() {
			let [lo, hi] = this.varint64();
			return lo !== 0 || hi !== 0;
		}
		/**
		* Read a `fixed32` field, an unsigned, fixed-length 32-bit integer.
		*/
		fixed32() {
			return this.view.getUint32((this.pos += 4) - 4, true);
		}
		/**
		* Read a `sfixed32` field, a signed, fixed-length 32-bit integer.
		*/
		sfixed32() {
			return this.view.getInt32((this.pos += 4) - 4, true);
		}
		/**
		* Read a `fixed64` field, an unsigned, fixed-length 64 bit integer.
		*/
		fixed64() {
			return protoInt64.uDec(this.sfixed32(), this.sfixed32());
		}
		/**
		* Read a `fixed64` field, a signed, fixed-length 64-bit integer.
		*/
		sfixed64() {
			return protoInt64.dec(this.sfixed32(), this.sfixed32());
		}
		/**
		* Read a `float` field, 32-bit floating point number.
		*/
		float() {
			return this.view.getFloat32((this.pos += 4) - 4, true);
		}
		/**
		* Read a `double` field, a 64-bit floating point number.
		*/
		double() {
			return this.view.getFloat64((this.pos += 8) - 8, true);
		}
		/**
		* Read a `bytes` field, length-delimited arbitrary data.
		*/
		bytes() {
			let len = this.uint32(), start = this.pos;
			this.pos += len;
			this.assertBounds();
			return this.buf.subarray(start, start + len);
		}
		/**
		* Read a `string` field, length-delimited data converted to UTF-8 text.
		*/
		string() {
			return this.decodeUtf8(this.bytes());
		}
	};
	/**
	* Assert a valid signed protobuf 32-bit integer as a number or string.
	*/
	function assertInt32(arg) {
		if (typeof arg == "string") arg = Number(arg);
		else if (typeof arg != "number") throw new Error("invalid int32: " + typeof arg);
		if (!Number.isInteger(arg) || arg > 2147483647 || arg < -2147483648) throw new Error("invalid int32: " + arg);
	}
	/**
	* Assert a valid unsigned protobuf 32-bit integer as a number or string.
	*/
	function assertUInt32(arg) {
		if (typeof arg == "string") arg = Number(arg);
		else if (typeof arg != "number") throw new Error("invalid uint32: " + typeof arg);
		if (!Number.isInteger(arg) || arg > 4294967295 || arg < 0) throw new Error("invalid uint32: " + arg);
	}
	/**
	* Assert a valid protobuf float value as a number or string.
	*/
	function assertFloat32(arg) {
		if (typeof arg == "string") {
			const o = arg;
			arg = Number(arg);
			if (Number.isNaN(arg) && o !== "NaN") throw new Error("invalid float32: " + o);
		} else if (typeof arg != "number") throw new Error("invalid float32: " + typeof arg);
		if (Number.isFinite(arg) && (arg > 34028234663852886e22 || arg < -34028234663852886e22)) throw new Error("invalid float32: " + arg);
	}
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/node_modules/@vot.js/shared/dist/protos/yandex.js
	var StreamInterval;
	(function(StreamInterval) {
		StreamInterval[StreamInterval["NO_CONNECTION"] = 0] = "NO_CONNECTION";
		StreamInterval[StreamInterval["TRANSLATING"] = 10] = "TRANSLATING";
		StreamInterval[StreamInterval["STREAMING"] = 20] = "STREAMING";
		StreamInterval[StreamInterval["UNRECOGNIZED"] = -1] = "UNRECOGNIZED";
	})(StreamInterval || (StreamInterval = {}));
	function streamIntervalFromJSON(object) {
		switch (object) {
			case 0:
			case "NO_CONNECTION": return StreamInterval.NO_CONNECTION;
			case 10:
			case "TRANSLATING": return StreamInterval.TRANSLATING;
			case 20:
			case "STREAMING": return StreamInterval.STREAMING;
			default: return StreamInterval.UNRECOGNIZED;
		}
	}
	function streamIntervalToJSON(object) {
		switch (object) {
			case StreamInterval.NO_CONNECTION: return "NO_CONNECTION";
			case StreamInterval.TRANSLATING: return "TRANSLATING";
			case StreamInterval.STREAMING: return "STREAMING";
			case StreamInterval.UNRECOGNIZED:
			default: return "UNRECOGNIZED";
		}
	}
	function createBaseVideoTranslationHelpObject() {
		return {
			target: "",
			targetUrl: ""
		};
	}
	var VideoTranslationHelpObject = {
		encode(message, writer = new BinaryWriter()) {
			if (message.target !== "") writer.uint32(10).string(message.target);
			if (message.targetUrl !== "") writer.uint32(18).string(message.targetUrl);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoTranslationHelpObject();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.target = reader.string();
						continue;
					case 2:
						if (tag !== 18) break;
						message.targetUrl = reader.string();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				target: isSet(object.target) ? globalThis.String(object.target) : "",
				targetUrl: isSet(object.targetUrl) ? globalThis.String(object.targetUrl) : ""
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.target !== "") obj.target = message.target;
			if (message.targetUrl !== "") obj.targetUrl = message.targetUrl;
			return obj;
		},
		create(base) {
			return VideoTranslationHelpObject.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoTranslationHelpObject();
			message.target = object.target ?? "";
			message.targetUrl = object.targetUrl ?? "";
			return message;
		}
	};
	function createBaseVideoTranslationRequest() {
		return {
			url: "",
			deviceId: void 0,
			firstRequest: false,
			duration: 0,
			unknown0: 0,
			language: "",
			forceSourceLang: false,
			unknown1: 0,
			translationHelp: [],
			wasStream: false,
			responseLanguage: "",
			unknown2: 0,
			unknown3: 0,
			bypassCache: false,
			useLivelyVoice: false,
			videoTitle: ""
		};
	}
	var VideoTranslationRequest = {
		encode(message, writer = new BinaryWriter()) {
			if (message.url !== "") writer.uint32(26).string(message.url);
			if (message.deviceId !== void 0) writer.uint32(34).string(message.deviceId);
			if (message.firstRequest !== false) writer.uint32(40).bool(message.firstRequest);
			if (message.duration !== 0) writer.uint32(49).double(message.duration);
			if (message.unknown0 !== 0) writer.uint32(56).int32(message.unknown0);
			if (message.language !== "") writer.uint32(66).string(message.language);
			if (message.forceSourceLang !== false) writer.uint32(72).bool(message.forceSourceLang);
			if (message.unknown1 !== 0) writer.uint32(80).int32(message.unknown1);
			for (const v of message.translationHelp) VideoTranslationHelpObject.encode(v, writer.uint32(90).fork()).join();
			if (message.wasStream !== false) writer.uint32(104).bool(message.wasStream);
			if (message.responseLanguage !== "") writer.uint32(114).string(message.responseLanguage);
			if (message.unknown2 !== 0) writer.uint32(120).int32(message.unknown2);
			if (message.unknown3 !== 0) writer.uint32(128).int32(message.unknown3);
			if (message.bypassCache !== false) writer.uint32(136).bool(message.bypassCache);
			if (message.useLivelyVoice !== false) writer.uint32(144).bool(message.useLivelyVoice);
			if (message.videoTitle !== "") writer.uint32(154).string(message.videoTitle);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoTranslationRequest();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 3:
						if (tag !== 26) break;
						message.url = reader.string();
						continue;
					case 4:
						if (tag !== 34) break;
						message.deviceId = reader.string();
						continue;
					case 5:
						if (tag !== 40) break;
						message.firstRequest = reader.bool();
						continue;
					case 6:
						if (tag !== 49) break;
						message.duration = reader.double();
						continue;
					case 7:
						if (tag !== 56) break;
						message.unknown0 = reader.int32();
						continue;
					case 8:
						if (tag !== 66) break;
						message.language = reader.string();
						continue;
					case 9:
						if (tag !== 72) break;
						message.forceSourceLang = reader.bool();
						continue;
					case 10:
						if (tag !== 80) break;
						message.unknown1 = reader.int32();
						continue;
					case 11:
						if (tag !== 90) break;
						message.translationHelp.push(VideoTranslationHelpObject.decode(reader, reader.uint32()));
						continue;
					case 13:
						if (tag !== 104) break;
						message.wasStream = reader.bool();
						continue;
					case 14:
						if (tag !== 114) break;
						message.responseLanguage = reader.string();
						continue;
					case 15:
						if (tag !== 120) break;
						message.unknown2 = reader.int32();
						continue;
					case 16:
						if (tag !== 128) break;
						message.unknown3 = reader.int32();
						continue;
					case 17:
						if (tag !== 136) break;
						message.bypassCache = reader.bool();
						continue;
					case 18:
						if (tag !== 144) break;
						message.useLivelyVoice = reader.bool();
						continue;
					case 19:
						if (tag !== 154) break;
						message.videoTitle = reader.string();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				url: isSet(object.url) ? globalThis.String(object.url) : "",
				deviceId: isSet(object.deviceId) ? globalThis.String(object.deviceId) : void 0,
				firstRequest: isSet(object.firstRequest) ? globalThis.Boolean(object.firstRequest) : false,
				duration: isSet(object.duration) ? globalThis.Number(object.duration) : 0,
				unknown0: isSet(object.unknown0) ? globalThis.Number(object.unknown0) : 0,
				language: isSet(object.language) ? globalThis.String(object.language) : "",
				forceSourceLang: isSet(object.forceSourceLang) ? globalThis.Boolean(object.forceSourceLang) : false,
				unknown1: isSet(object.unknown1) ? globalThis.Number(object.unknown1) : 0,
				translationHelp: globalThis.Array.isArray(object?.translationHelp) ? object.translationHelp.map((e) => VideoTranslationHelpObject.fromJSON(e)) : [],
				wasStream: isSet(object.wasStream) ? globalThis.Boolean(object.wasStream) : false,
				responseLanguage: isSet(object.responseLanguage) ? globalThis.String(object.responseLanguage) : "",
				unknown2: isSet(object.unknown2) ? globalThis.Number(object.unknown2) : 0,
				unknown3: isSet(object.unknown3) ? globalThis.Number(object.unknown3) : 0,
				bypassCache: isSet(object.bypassCache) ? globalThis.Boolean(object.bypassCache) : false,
				useLivelyVoice: isSet(object.useLivelyVoice) ? globalThis.Boolean(object.useLivelyVoice) : false,
				videoTitle: isSet(object.videoTitle) ? globalThis.String(object.videoTitle) : ""
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.url !== "") obj.url = message.url;
			if (message.deviceId !== void 0) obj.deviceId = message.deviceId;
			if (message.firstRequest !== false) obj.firstRequest = message.firstRequest;
			if (message.duration !== 0) obj.duration = message.duration;
			if (message.unknown0 !== 0) obj.unknown0 = Math.round(message.unknown0);
			if (message.language !== "") obj.language = message.language;
			if (message.forceSourceLang !== false) obj.forceSourceLang = message.forceSourceLang;
			if (message.unknown1 !== 0) obj.unknown1 = Math.round(message.unknown1);
			if (message.translationHelp?.length) obj.translationHelp = message.translationHelp.map((e) => VideoTranslationHelpObject.toJSON(e));
			if (message.wasStream !== false) obj.wasStream = message.wasStream;
			if (message.responseLanguage !== "") obj.responseLanguage = message.responseLanguage;
			if (message.unknown2 !== 0) obj.unknown2 = Math.round(message.unknown2);
			if (message.unknown3 !== 0) obj.unknown3 = Math.round(message.unknown3);
			if (message.bypassCache !== false) obj.bypassCache = message.bypassCache;
			if (message.useLivelyVoice !== false) obj.useLivelyVoice = message.useLivelyVoice;
			if (message.videoTitle !== "") obj.videoTitle = message.videoTitle;
			return obj;
		},
		create(base) {
			return VideoTranslationRequest.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoTranslationRequest();
			message.url = object.url ?? "";
			message.deviceId = object.deviceId ?? void 0;
			message.firstRequest = object.firstRequest ?? false;
			message.duration = object.duration ?? 0;
			message.unknown0 = object.unknown0 ?? 0;
			message.language = object.language ?? "";
			message.forceSourceLang = object.forceSourceLang ?? false;
			message.unknown1 = object.unknown1 ?? 0;
			message.translationHelp = object.translationHelp?.map((e) => VideoTranslationHelpObject.fromPartial(e)) || [];
			message.wasStream = object.wasStream ?? false;
			message.responseLanguage = object.responseLanguage ?? "";
			message.unknown2 = object.unknown2 ?? 0;
			message.unknown3 = object.unknown3 ?? 0;
			message.bypassCache = object.bypassCache ?? false;
			message.useLivelyVoice = object.useLivelyVoice ?? false;
			message.videoTitle = object.videoTitle ?? "";
			return message;
		}
	};
	function createBaseVideoTranslationResponse() {
		return {
			url: void 0,
			duration: void 0,
			status: 0,
			remainingTime: void 0,
			unknown0: void 0,
			translationId: "",
			language: void 0,
			message: void 0,
			isLivelyVoice: false,
			unknown2: void 0,
			shouldRetry: void 0,
			unknown3: void 0
		};
	}
	var VideoTranslationResponse = {
		encode(message, writer = new BinaryWriter()) {
			if (message.url !== void 0) writer.uint32(10).string(message.url);
			if (message.duration !== void 0) writer.uint32(17).double(message.duration);
			if (message.status !== 0) writer.uint32(32).int32(message.status);
			if (message.remainingTime !== void 0) writer.uint32(40).int32(message.remainingTime);
			if (message.unknown0 !== void 0) writer.uint32(48).int32(message.unknown0);
			if (message.translationId !== "") writer.uint32(58).string(message.translationId);
			if (message.language !== void 0) writer.uint32(66).string(message.language);
			if (message.message !== void 0) writer.uint32(74).string(message.message);
			if (message.isLivelyVoice !== false) writer.uint32(80).bool(message.isLivelyVoice);
			if (message.unknown2 !== void 0) writer.uint32(88).int32(message.unknown2);
			if (message.shouldRetry !== void 0) writer.uint32(96).int32(message.shouldRetry);
			if (message.unknown3 !== void 0) writer.uint32(104).int32(message.unknown3);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoTranslationResponse();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.url = reader.string();
						continue;
					case 2:
						if (tag !== 17) break;
						message.duration = reader.double();
						continue;
					case 4:
						if (tag !== 32) break;
						message.status = reader.int32();
						continue;
					case 5:
						if (tag !== 40) break;
						message.remainingTime = reader.int32();
						continue;
					case 6:
						if (tag !== 48) break;
						message.unknown0 = reader.int32();
						continue;
					case 7:
						if (tag !== 58) break;
						message.translationId = reader.string();
						continue;
					case 8:
						if (tag !== 66) break;
						message.language = reader.string();
						continue;
					case 9:
						if (tag !== 74) break;
						message.message = reader.string();
						continue;
					case 10:
						if (tag !== 80) break;
						message.isLivelyVoice = reader.bool();
						continue;
					case 11:
						if (tag !== 88) break;
						message.unknown2 = reader.int32();
						continue;
					case 12:
						if (tag !== 96) break;
						message.shouldRetry = reader.int32();
						continue;
					case 13:
						if (tag !== 104) break;
						message.unknown3 = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				url: isSet(object.url) ? globalThis.String(object.url) : void 0,
				duration: isSet(object.duration) ? globalThis.Number(object.duration) : void 0,
				status: isSet(object.status) ? globalThis.Number(object.status) : 0,
				remainingTime: isSet(object.remainingTime) ? globalThis.Number(object.remainingTime) : void 0,
				unknown0: isSet(object.unknown0) ? globalThis.Number(object.unknown0) : void 0,
				translationId: isSet(object.translationId) ? globalThis.String(object.translationId) : "",
				language: isSet(object.language) ? globalThis.String(object.language) : void 0,
				message: isSet(object.message) ? globalThis.String(object.message) : void 0,
				isLivelyVoice: isSet(object.isLivelyVoice) ? globalThis.Boolean(object.isLivelyVoice) : false,
				unknown2: isSet(object.unknown2) ? globalThis.Number(object.unknown2) : void 0,
				shouldRetry: isSet(object.shouldRetry) ? globalThis.Number(object.shouldRetry) : void 0,
				unknown3: isSet(object.unknown3) ? globalThis.Number(object.unknown3) : void 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.url !== void 0) obj.url = message.url;
			if (message.duration !== void 0) obj.duration = message.duration;
			if (message.status !== 0) obj.status = Math.round(message.status);
			if (message.remainingTime !== void 0) obj.remainingTime = Math.round(message.remainingTime);
			if (message.unknown0 !== void 0) obj.unknown0 = Math.round(message.unknown0);
			if (message.translationId !== "") obj.translationId = message.translationId;
			if (message.language !== void 0) obj.language = message.language;
			if (message.message !== void 0) obj.message = message.message;
			if (message.isLivelyVoice !== false) obj.isLivelyVoice = message.isLivelyVoice;
			if (message.unknown2 !== void 0) obj.unknown2 = Math.round(message.unknown2);
			if (message.shouldRetry !== void 0) obj.shouldRetry = Math.round(message.shouldRetry);
			if (message.unknown3 !== void 0) obj.unknown3 = Math.round(message.unknown3);
			return obj;
		},
		create(base) {
			return VideoTranslationResponse.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoTranslationResponse();
			message.url = object.url ?? void 0;
			message.duration = object.duration ?? void 0;
			message.status = object.status ?? 0;
			message.remainingTime = object.remainingTime ?? void 0;
			message.unknown0 = object.unknown0 ?? void 0;
			message.translationId = object.translationId ?? "";
			message.language = object.language ?? void 0;
			message.message = object.message ?? void 0;
			message.isLivelyVoice = object.isLivelyVoice ?? false;
			message.unknown2 = object.unknown2 ?? void 0;
			message.shouldRetry = object.shouldRetry ?? void 0;
			message.unknown3 = object.unknown3 ?? void 0;
			return message;
		}
	};
	function createBaseVideoTranslationCacheItem() {
		return {
			status: 0,
			remainingTime: void 0,
			message: void 0,
			unknown0: void 0
		};
	}
	var VideoTranslationCacheItem = {
		encode(message, writer = new BinaryWriter()) {
			if (message.status !== 0) writer.uint32(8).int32(message.status);
			if (message.remainingTime !== void 0) writer.uint32(16).int32(message.remainingTime);
			if (message.message !== void 0) writer.uint32(26).string(message.message);
			if (message.unknown0 !== void 0) writer.uint32(32).int32(message.unknown0);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoTranslationCacheItem();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 8) break;
						message.status = reader.int32();
						continue;
					case 2:
						if (tag !== 16) break;
						message.remainingTime = reader.int32();
						continue;
					case 3:
						if (tag !== 26) break;
						message.message = reader.string();
						continue;
					case 4:
						if (tag !== 32) break;
						message.unknown0 = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				status: isSet(object.status) ? globalThis.Number(object.status) : 0,
				remainingTime: isSet(object.remainingTime) ? globalThis.Number(object.remainingTime) : void 0,
				message: isSet(object.message) ? globalThis.String(object.message) : void 0,
				unknown0: isSet(object.unknown0) ? globalThis.Number(object.unknown0) : void 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.status !== 0) obj.status = Math.round(message.status);
			if (message.remainingTime !== void 0) obj.remainingTime = Math.round(message.remainingTime);
			if (message.message !== void 0) obj.message = message.message;
			if (message.unknown0 !== void 0) obj.unknown0 = Math.round(message.unknown0);
			return obj;
		},
		create(base) {
			return VideoTranslationCacheItem.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoTranslationCacheItem();
			message.status = object.status ?? 0;
			message.remainingTime = object.remainingTime ?? void 0;
			message.message = object.message ?? void 0;
			message.unknown0 = object.unknown0 ?? void 0;
			return message;
		}
	};
	function createBaseVideoTranslationCacheRequest() {
		return {
			url: "",
			duration: 0,
			language: "",
			responseLanguage: ""
		};
	}
	var VideoTranslationCacheRequest = {
		encode(message, writer = new BinaryWriter()) {
			if (message.url !== "") writer.uint32(10).string(message.url);
			if (message.duration !== 0) writer.uint32(17).double(message.duration);
			if (message.language !== "") writer.uint32(26).string(message.language);
			if (message.responseLanguage !== "") writer.uint32(34).string(message.responseLanguage);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoTranslationCacheRequest();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.url = reader.string();
						continue;
					case 2:
						if (tag !== 17) break;
						message.duration = reader.double();
						continue;
					case 3:
						if (tag !== 26) break;
						message.language = reader.string();
						continue;
					case 4:
						if (tag !== 34) break;
						message.responseLanguage = reader.string();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				url: isSet(object.url) ? globalThis.String(object.url) : "",
				duration: isSet(object.duration) ? globalThis.Number(object.duration) : 0,
				language: isSet(object.language) ? globalThis.String(object.language) : "",
				responseLanguage: isSet(object.responseLanguage) ? globalThis.String(object.responseLanguage) : ""
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.url !== "") obj.url = message.url;
			if (message.duration !== 0) obj.duration = message.duration;
			if (message.language !== "") obj.language = message.language;
			if (message.responseLanguage !== "") obj.responseLanguage = message.responseLanguage;
			return obj;
		},
		create(base) {
			return VideoTranslationCacheRequest.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoTranslationCacheRequest();
			message.url = object.url ?? "";
			message.duration = object.duration ?? 0;
			message.language = object.language ?? "";
			message.responseLanguage = object.responseLanguage ?? "";
			return message;
		}
	};
	function createBaseVideoTranslationCacheResponse() {
		return {
			default: void 0,
			cloning: void 0
		};
	}
	var VideoTranslationCacheResponse = {
		encode(message, writer = new BinaryWriter()) {
			if (message.default !== void 0) VideoTranslationCacheItem.encode(message.default, writer.uint32(10).fork()).join();
			if (message.cloning !== void 0) VideoTranslationCacheItem.encode(message.cloning, writer.uint32(18).fork()).join();
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoTranslationCacheResponse();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.default = VideoTranslationCacheItem.decode(reader, reader.uint32());
						continue;
					case 2:
						if (tag !== 18) break;
						message.cloning = VideoTranslationCacheItem.decode(reader, reader.uint32());
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				default: isSet(object.default) ? VideoTranslationCacheItem.fromJSON(object.default) : void 0,
				cloning: isSet(object.cloning) ? VideoTranslationCacheItem.fromJSON(object.cloning) : void 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.default !== void 0) obj.default = VideoTranslationCacheItem.toJSON(message.default);
			if (message.cloning !== void 0) obj.cloning = VideoTranslationCacheItem.toJSON(message.cloning);
			return obj;
		},
		create(base) {
			return VideoTranslationCacheResponse.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoTranslationCacheResponse();
			message.default = object.default !== void 0 && object.default !== null ? VideoTranslationCacheItem.fromPartial(object.default) : void 0;
			message.cloning = object.cloning !== void 0 && object.cloning !== null ? VideoTranslationCacheItem.fromPartial(object.cloning) : void 0;
			return message;
		}
	};
	function createBaseVideoLangCacheRequest() {
		return {
			url: "",
			title: ""
		};
	}
	var VideoLangCacheRequest = {
		encode(message, writer = new BinaryWriter()) {
			if (message.url !== "") writer.uint32(10).string(message.url);
			if (message.title !== "") writer.uint32(18).string(message.title);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoLangCacheRequest();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.url = reader.string();
						continue;
					case 2:
						if (tag !== 18) break;
						message.title = reader.string();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				url: isSet(object.url) ? globalThis.String(object.url) : "",
				title: isSet(object.title) ? globalThis.String(object.title) : ""
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.url !== "") obj.url = message.url;
			if (message.title !== "") obj.title = message.title;
			return obj;
		},
		create(base) {
			return VideoLangCacheRequest.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoLangCacheRequest();
			message.url = object.url ?? "";
			message.title = object.title ?? "";
			return message;
		}
	};
	function createBaseVideoLangCacheResponse() {
		return {
			url: "",
			status: 0,
			unknown1: 0
		};
	}
	var VideoLangCacheResponse = {
		encode(message, writer = new BinaryWriter()) {
			if (message.url !== "") writer.uint32(10).string(message.url);
			if (message.status !== 0) writer.uint32(24).int32(message.status);
			if (message.unknown1 !== 0) writer.uint32(40).int32(message.unknown1);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoLangCacheResponse();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.url = reader.string();
						continue;
					case 3:
						if (tag !== 24) break;
						message.status = reader.int32();
						continue;
					case 5:
						if (tag !== 40) break;
						message.unknown1 = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				url: isSet(object.url) ? globalThis.String(object.url) : "",
				status: isSet(object.status) ? globalThis.Number(object.status) : 0,
				unknown1: isSet(object.unknown1) ? globalThis.Number(object.unknown1) : 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.url !== "") obj.url = message.url;
			if (message.status !== 0) obj.status = Math.round(message.status);
			if (message.unknown1 !== 0) obj.unknown1 = Math.round(message.unknown1);
			return obj;
		},
		create(base) {
			return VideoLangCacheResponse.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoLangCacheResponse();
			message.url = object.url ?? "";
			message.status = object.status ?? 0;
			message.unknown1 = object.unknown1 ?? 0;
			return message;
		}
	};
	function createBaseAudioBufferObject() {
		return {
			audioFile: /* @__PURE__ */ new Uint8Array(0),
			fileId: ""
		};
	}
	var AudioBufferObject = {
		encode(message, writer = new BinaryWriter()) {
			if (message.audioFile.length !== 0) writer.uint32(18).bytes(message.audioFile);
			if (message.fileId !== "") writer.uint32(10).string(message.fileId);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseAudioBufferObject();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 2:
						if (tag !== 18) break;
						message.audioFile = reader.bytes();
						continue;
					case 1:
						if (tag !== 10) break;
						message.fileId = reader.string();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				audioFile: isSet(object.audioFile) ? bytesFromBase64(object.audioFile) : /* @__PURE__ */ new Uint8Array(0),
				fileId: isSet(object.fileId) ? globalThis.String(object.fileId) : ""
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.audioFile.length !== 0) obj.audioFile = base64FromBytes(message.audioFile);
			if (message.fileId !== "") obj.fileId = message.fileId;
			return obj;
		},
		create(base) {
			return AudioBufferObject.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseAudioBufferObject();
			message.audioFile = object.audioFile ?? /* @__PURE__ */ new Uint8Array(0);
			message.fileId = object.fileId ?? "";
			return message;
		}
	};
	function createBasePartialAudioBufferObject() {
		return {
			audioFile: /* @__PURE__ */ new Uint8Array(0),
			chunkId: 0
		};
	}
	var PartialAudioBufferObject = {
		encode(message, writer = new BinaryWriter()) {
			if (message.audioFile.length !== 0) writer.uint32(18).bytes(message.audioFile);
			if (message.chunkId !== 0) writer.uint32(8).int32(message.chunkId);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBasePartialAudioBufferObject();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 2:
						if (tag !== 18) break;
						message.audioFile = reader.bytes();
						continue;
					case 1:
						if (tag !== 8) break;
						message.chunkId = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				audioFile: isSet(object.audioFile) ? bytesFromBase64(object.audioFile) : /* @__PURE__ */ new Uint8Array(0),
				chunkId: isSet(object.chunkId) ? globalThis.Number(object.chunkId) : 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.audioFile.length !== 0) obj.audioFile = base64FromBytes(message.audioFile);
			if (message.chunkId !== 0) obj.chunkId = Math.round(message.chunkId);
			return obj;
		},
		create(base) {
			return PartialAudioBufferObject.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBasePartialAudioBufferObject();
			message.audioFile = object.audioFile ?? /* @__PURE__ */ new Uint8Array(0);
			message.chunkId = object.chunkId ?? 0;
			return message;
		}
	};
	function createBaseChunkAudioObject() {
		return {
			audioBuffer: void 0,
			audioPartsLength: 0,
			fileId: "",
			version: 0
		};
	}
	var ChunkAudioObject = {
		encode(message, writer = new BinaryWriter()) {
			if (message.audioBuffer !== void 0) PartialAudioBufferObject.encode(message.audioBuffer, writer.uint32(10).fork()).join();
			if (message.audioPartsLength !== 0) writer.uint32(16).int32(message.audioPartsLength);
			if (message.fileId !== "") writer.uint32(26).string(message.fileId);
			if (message.version !== 0) writer.uint32(32).int32(message.version);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseChunkAudioObject();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.audioBuffer = PartialAudioBufferObject.decode(reader, reader.uint32());
						continue;
					case 2:
						if (tag !== 16) break;
						message.audioPartsLength = reader.int32();
						continue;
					case 3:
						if (tag !== 26) break;
						message.fileId = reader.string();
						continue;
					case 4:
						if (tag !== 32) break;
						message.version = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				audioBuffer: isSet(object.audioBuffer) ? PartialAudioBufferObject.fromJSON(object.audioBuffer) : void 0,
				audioPartsLength: isSet(object.audioPartsLength) ? globalThis.Number(object.audioPartsLength) : 0,
				fileId: isSet(object.fileId) ? globalThis.String(object.fileId) : "",
				version: isSet(object.version) ? globalThis.Number(object.version) : 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.audioBuffer !== void 0) obj.audioBuffer = PartialAudioBufferObject.toJSON(message.audioBuffer);
			if (message.audioPartsLength !== 0) obj.audioPartsLength = Math.round(message.audioPartsLength);
			if (message.fileId !== "") obj.fileId = message.fileId;
			if (message.version !== 0) obj.version = Math.round(message.version);
			return obj;
		},
		create(base) {
			return ChunkAudioObject.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseChunkAudioObject();
			message.audioBuffer = object.audioBuffer !== void 0 && object.audioBuffer !== null ? PartialAudioBufferObject.fromPartial(object.audioBuffer) : void 0;
			message.audioPartsLength = object.audioPartsLength ?? 0;
			message.fileId = object.fileId ?? "";
			message.version = object.version ?? 0;
			return message;
		}
	};
	function createBaseVideoTranslationAudioRequest() {
		return {
			translationId: "",
			url: "",
			partialAudioInfo: void 0,
			audioInfo: void 0
		};
	}
	var VideoTranslationAudioRequest = {
		encode(message, writer = new BinaryWriter()) {
			if (message.translationId !== "") writer.uint32(10).string(message.translationId);
			if (message.url !== "") writer.uint32(18).string(message.url);
			if (message.partialAudioInfo !== void 0) ChunkAudioObject.encode(message.partialAudioInfo, writer.uint32(34).fork()).join();
			if (message.audioInfo !== void 0) AudioBufferObject.encode(message.audioInfo, writer.uint32(50).fork()).join();
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoTranslationAudioRequest();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.translationId = reader.string();
						continue;
					case 2:
						if (tag !== 18) break;
						message.url = reader.string();
						continue;
					case 4:
						if (tag !== 34) break;
						message.partialAudioInfo = ChunkAudioObject.decode(reader, reader.uint32());
						continue;
					case 6:
						if (tag !== 50) break;
						message.audioInfo = AudioBufferObject.decode(reader, reader.uint32());
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				translationId: isSet(object.translationId) ? globalThis.String(object.translationId) : "",
				url: isSet(object.url) ? globalThis.String(object.url) : "",
				partialAudioInfo: isSet(object.partialAudioInfo) ? ChunkAudioObject.fromJSON(object.partialAudioInfo) : void 0,
				audioInfo: isSet(object.audioInfo) ? AudioBufferObject.fromJSON(object.audioInfo) : void 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.translationId !== "") obj.translationId = message.translationId;
			if (message.url !== "") obj.url = message.url;
			if (message.partialAudioInfo !== void 0) obj.partialAudioInfo = ChunkAudioObject.toJSON(message.partialAudioInfo);
			if (message.audioInfo !== void 0) obj.audioInfo = AudioBufferObject.toJSON(message.audioInfo);
			return obj;
		},
		create(base) {
			return VideoTranslationAudioRequest.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoTranslationAudioRequest();
			message.translationId = object.translationId ?? "";
			message.url = object.url ?? "";
			message.partialAudioInfo = object.partialAudioInfo !== void 0 && object.partialAudioInfo !== null ? ChunkAudioObject.fromPartial(object.partialAudioInfo) : void 0;
			message.audioInfo = object.audioInfo !== void 0 && object.audioInfo !== null ? AudioBufferObject.fromPartial(object.audioInfo) : void 0;
			return message;
		}
	};
	function createBaseVideoTranslationAudioResponse() {
		return {
			status: 0,
			remainingChunks: []
		};
	}
	var VideoTranslationAudioResponse = {
		encode(message, writer = new BinaryWriter()) {
			if (message.status !== 0) writer.uint32(8).int32(message.status);
			for (const v of message.remainingChunks) writer.uint32(18).string(v);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseVideoTranslationAudioResponse();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 8) break;
						message.status = reader.int32();
						continue;
					case 2:
						if (tag !== 18) break;
						message.remainingChunks.push(reader.string());
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				status: isSet(object.status) ? globalThis.Number(object.status) : 0,
				remainingChunks: globalThis.Array.isArray(object?.remainingChunks) ? object.remainingChunks.map((e) => globalThis.String(e)) : []
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.status !== 0) obj.status = Math.round(message.status);
			if (message.remainingChunks?.length) obj.remainingChunks = message.remainingChunks;
			return obj;
		},
		create(base) {
			return VideoTranslationAudioResponse.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseVideoTranslationAudioResponse();
			message.status = object.status ?? 0;
			message.remainingChunks = object.remainingChunks?.map((e) => e) || [];
			return message;
		}
	};
	function createBaseSubtitlesObject() {
		return {
			language: "",
			url: "",
			unknown0: 0,
			translatedLanguage: "",
			translatedUrl: "",
			unknown1: 0,
			unknown2: 0
		};
	}
	var SubtitlesObject = {
		encode(message, writer = new BinaryWriter()) {
			if (message.language !== "") writer.uint32(10).string(message.language);
			if (message.url !== "") writer.uint32(18).string(message.url);
			if (message.unknown0 !== 0) writer.uint32(24).int32(message.unknown0);
			if (message.translatedLanguage !== "") writer.uint32(34).string(message.translatedLanguage);
			if (message.translatedUrl !== "") writer.uint32(42).string(message.translatedUrl);
			if (message.unknown1 !== 0) writer.uint32(48).int32(message.unknown1);
			if (message.unknown2 !== 0) writer.uint32(56).int32(message.unknown2);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseSubtitlesObject();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.language = reader.string();
						continue;
					case 2:
						if (tag !== 18) break;
						message.url = reader.string();
						continue;
					case 3:
						if (tag !== 24) break;
						message.unknown0 = reader.int32();
						continue;
					case 4:
						if (tag !== 34) break;
						message.translatedLanguage = reader.string();
						continue;
					case 5:
						if (tag !== 42) break;
						message.translatedUrl = reader.string();
						continue;
					case 6:
						if (tag !== 48) break;
						message.unknown1 = reader.int32();
						continue;
					case 7:
						if (tag !== 56) break;
						message.unknown2 = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				language: isSet(object.language) ? globalThis.String(object.language) : "",
				url: isSet(object.url) ? globalThis.String(object.url) : "",
				unknown0: isSet(object.unknown0) ? globalThis.Number(object.unknown0) : 0,
				translatedLanguage: isSet(object.translatedLanguage) ? globalThis.String(object.translatedLanguage) : "",
				translatedUrl: isSet(object.translatedUrl) ? globalThis.String(object.translatedUrl) : "",
				unknown1: isSet(object.unknown1) ? globalThis.Number(object.unknown1) : 0,
				unknown2: isSet(object.unknown2) ? globalThis.Number(object.unknown2) : 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.language !== "") obj.language = message.language;
			if (message.url !== "") obj.url = message.url;
			if (message.unknown0 !== 0) obj.unknown0 = Math.round(message.unknown0);
			if (message.translatedLanguage !== "") obj.translatedLanguage = message.translatedLanguage;
			if (message.translatedUrl !== "") obj.translatedUrl = message.translatedUrl;
			if (message.unknown1 !== 0) obj.unknown1 = Math.round(message.unknown1);
			if (message.unknown2 !== 0) obj.unknown2 = Math.round(message.unknown2);
			return obj;
		},
		create(base) {
			return SubtitlesObject.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseSubtitlesObject();
			message.language = object.language ?? "";
			message.url = object.url ?? "";
			message.unknown0 = object.unknown0 ?? 0;
			message.translatedLanguage = object.translatedLanguage ?? "";
			message.translatedUrl = object.translatedUrl ?? "";
			message.unknown1 = object.unknown1 ?? 0;
			message.unknown2 = object.unknown2 ?? 0;
			return message;
		}
	};
	function createBaseSubtitlesRequest() {
		return {
			url: "",
			language: ""
		};
	}
	var SubtitlesRequest = {
		encode(message, writer = new BinaryWriter()) {
			if (message.url !== "") writer.uint32(10).string(message.url);
			if (message.language !== "") writer.uint32(18).string(message.language);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseSubtitlesRequest();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.url = reader.string();
						continue;
					case 2:
						if (tag !== 18) break;
						message.language = reader.string();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				url: isSet(object.url) ? globalThis.String(object.url) : "",
				language: isSet(object.language) ? globalThis.String(object.language) : ""
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.url !== "") obj.url = message.url;
			if (message.language !== "") obj.language = message.language;
			return obj;
		},
		create(base) {
			return SubtitlesRequest.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseSubtitlesRequest();
			message.url = object.url ?? "";
			message.language = object.language ?? "";
			return message;
		}
	};
	function createBaseSubtitlesResponse() {
		return {
			waiting: false,
			subtitles: []
		};
	}
	var SubtitlesResponse = {
		encode(message, writer = new BinaryWriter()) {
			if (message.waiting !== false) writer.uint32(8).bool(message.waiting);
			for (const v of message.subtitles) SubtitlesObject.encode(v, writer.uint32(18).fork()).join();
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseSubtitlesResponse();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 8) break;
						message.waiting = reader.bool();
						continue;
					case 2:
						if (tag !== 18) break;
						message.subtitles.push(SubtitlesObject.decode(reader, reader.uint32()));
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				waiting: isSet(object.waiting) ? globalThis.Boolean(object.waiting) : false,
				subtitles: globalThis.Array.isArray(object?.subtitles) ? object.subtitles.map((e) => SubtitlesObject.fromJSON(e)) : []
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.waiting !== false) obj.waiting = message.waiting;
			if (message.subtitles?.length) obj.subtitles = message.subtitles.map((e) => SubtitlesObject.toJSON(e));
			return obj;
		},
		create(base) {
			return SubtitlesResponse.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseSubtitlesResponse();
			message.waiting = object.waiting ?? false;
			message.subtitles = object.subtitles?.map((e) => SubtitlesObject.fromPartial(e)) || [];
			return message;
		}
	};
	function createBaseStreamTranslationObject() {
		return {
			url: "",
			timestamp: ""
		};
	}
	var StreamTranslationObject = {
		encode(message, writer = new BinaryWriter()) {
			if (message.url !== "") writer.uint32(10).string(message.url);
			if (message.timestamp !== "") writer.uint32(18).string(message.timestamp);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseStreamTranslationObject();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.url = reader.string();
						continue;
					case 2:
						if (tag !== 18) break;
						message.timestamp = reader.string();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				url: isSet(object.url) ? globalThis.String(object.url) : "",
				timestamp: isSet(object.timestamp) ? globalThis.String(object.timestamp) : ""
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.url !== "") obj.url = message.url;
			if (message.timestamp !== "") obj.timestamp = message.timestamp;
			return obj;
		},
		create(base) {
			return StreamTranslationObject.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseStreamTranslationObject();
			message.url = object.url ?? "";
			message.timestamp = object.timestamp ?? "";
			return message;
		}
	};
	function createBaseStreamTranslationRequest() {
		return {
			url: "",
			language: "",
			responseLanguage: "",
			unknown0: 0,
			unknown1: 0
		};
	}
	var StreamTranslationRequest = {
		encode(message, writer = new BinaryWriter()) {
			if (message.url !== "") writer.uint32(10).string(message.url);
			if (message.language !== "") writer.uint32(18).string(message.language);
			if (message.responseLanguage !== "") writer.uint32(26).string(message.responseLanguage);
			if (message.unknown0 !== 0) writer.uint32(40).int32(message.unknown0);
			if (message.unknown1 !== 0) writer.uint32(48).int32(message.unknown1);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseStreamTranslationRequest();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.url = reader.string();
						continue;
					case 2:
						if (tag !== 18) break;
						message.language = reader.string();
						continue;
					case 3:
						if (tag !== 26) break;
						message.responseLanguage = reader.string();
						continue;
					case 5:
						if (tag !== 40) break;
						message.unknown0 = reader.int32();
						continue;
					case 6:
						if (tag !== 48) break;
						message.unknown1 = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				url: isSet(object.url) ? globalThis.String(object.url) : "",
				language: isSet(object.language) ? globalThis.String(object.language) : "",
				responseLanguage: isSet(object.responseLanguage) ? globalThis.String(object.responseLanguage) : "",
				unknown0: isSet(object.unknown0) ? globalThis.Number(object.unknown0) : 0,
				unknown1: isSet(object.unknown1) ? globalThis.Number(object.unknown1) : 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.url !== "") obj.url = message.url;
			if (message.language !== "") obj.language = message.language;
			if (message.responseLanguage !== "") obj.responseLanguage = message.responseLanguage;
			if (message.unknown0 !== 0) obj.unknown0 = Math.round(message.unknown0);
			if (message.unknown1 !== 0) obj.unknown1 = Math.round(message.unknown1);
			return obj;
		},
		create(base) {
			return StreamTranslationRequest.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseStreamTranslationRequest();
			message.url = object.url ?? "";
			message.language = object.language ?? "";
			message.responseLanguage = object.responseLanguage ?? "";
			message.unknown0 = object.unknown0 ?? 0;
			message.unknown1 = object.unknown1 ?? 0;
			return message;
		}
	};
	function createBaseStreamTranslationResponse() {
		return {
			interval: 0,
			translatedInfo: void 0,
			pingId: void 0
		};
	}
	var StreamTranslationResponse = {
		encode(message, writer = new BinaryWriter()) {
			if (message.interval !== 0) writer.uint32(8).int32(message.interval);
			if (message.translatedInfo !== void 0) StreamTranslationObject.encode(message.translatedInfo, writer.uint32(18).fork()).join();
			if (message.pingId !== void 0) writer.uint32(24).int32(message.pingId);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseStreamTranslationResponse();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 8) break;
						message.interval = reader.int32();
						continue;
					case 2:
						if (tag !== 18) break;
						message.translatedInfo = StreamTranslationObject.decode(reader, reader.uint32());
						continue;
					case 3:
						if (tag !== 24) break;
						message.pingId = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				interval: isSet(object.interval) ? streamIntervalFromJSON(object.interval) : 0,
				translatedInfo: isSet(object.translatedInfo) ? StreamTranslationObject.fromJSON(object.translatedInfo) : void 0,
				pingId: isSet(object.pingId) ? globalThis.Number(object.pingId) : void 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.interval !== 0) obj.interval = streamIntervalToJSON(message.interval);
			if (message.translatedInfo !== void 0) obj.translatedInfo = StreamTranslationObject.toJSON(message.translatedInfo);
			if (message.pingId !== void 0) obj.pingId = Math.round(message.pingId);
			return obj;
		},
		create(base) {
			return StreamTranslationResponse.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseStreamTranslationResponse();
			message.interval = object.interval ?? 0;
			message.translatedInfo = object.translatedInfo !== void 0 && object.translatedInfo !== null ? StreamTranslationObject.fromPartial(object.translatedInfo) : void 0;
			message.pingId = object.pingId ?? void 0;
			return message;
		}
	};
	function createBaseStreamPingRequest() {
		return { pingId: 0 };
	}
	var StreamPingRequest = {
		encode(message, writer = new BinaryWriter()) {
			if (message.pingId !== 0) writer.uint32(8).int32(message.pingId);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseStreamPingRequest();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 8) break;
						message.pingId = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return { pingId: isSet(object.pingId) ? globalThis.Number(object.pingId) : 0 };
		},
		toJSON(message) {
			const obj = {};
			if (message.pingId !== 0) obj.pingId = Math.round(message.pingId);
			return obj;
		},
		create(base) {
			return StreamPingRequest.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseStreamPingRequest();
			message.pingId = object.pingId ?? 0;
			return message;
		}
	};
	function createBaseYandexSessionRequest() {
		return {
			uuid: "",
			module: ""
		};
	}
	var YandexSessionRequest = {
		encode(message, writer = new BinaryWriter()) {
			if (message.uuid !== "") writer.uint32(10).string(message.uuid);
			if (message.module !== "") writer.uint32(18).string(message.module);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseYandexSessionRequest();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.uuid = reader.string();
						continue;
					case 2:
						if (tag !== 18) break;
						message.module = reader.string();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				uuid: isSet(object.uuid) ? globalThis.String(object.uuid) : "",
				module: isSet(object.module) ? globalThis.String(object.module) : ""
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.uuid !== "") obj.uuid = message.uuid;
			if (message.module !== "") obj.module = message.module;
			return obj;
		},
		create(base) {
			return YandexSessionRequest.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseYandexSessionRequest();
			message.uuid = object.uuid ?? "";
			message.module = object.module ?? "";
			return message;
		}
	};
	function createBaseYandexSessionResponse() {
		return {
			secretKey: "",
			expires: 0
		};
	}
	var YandexSessionResponse = {
		encode(message, writer = new BinaryWriter()) {
			if (message.secretKey !== "") writer.uint32(10).string(message.secretKey);
			if (message.expires !== 0) writer.uint32(16).int32(message.expires);
			return writer;
		},
		decode(input, length) {
			const reader = input instanceof BinaryReader ? input : new BinaryReader(input);
			const end = length === void 0 ? reader.len : reader.pos + length;
			const message = createBaseYandexSessionResponse();
			while (reader.pos < end) {
				const tag = reader.uint32();
				switch (tag >>> 3) {
					case 1:
						if (tag !== 10) break;
						message.secretKey = reader.string();
						continue;
					case 2:
						if (tag !== 16) break;
						message.expires = reader.int32();
						continue;
				}
				if ((tag & 7) === 4 || tag === 0) break;
				reader.skip(tag & 7);
			}
			return message;
		},
		fromJSON(object) {
			return {
				secretKey: isSet(object.secretKey) ? globalThis.String(object.secretKey) : "",
				expires: isSet(object.expires) ? globalThis.Number(object.expires) : 0
			};
		},
		toJSON(message) {
			const obj = {};
			if (message.secretKey !== "") obj.secretKey = message.secretKey;
			if (message.expires !== 0) obj.expires = Math.round(message.expires);
			return obj;
		},
		create(base) {
			return YandexSessionResponse.fromPartial(base ?? {});
		},
		fromPartial(object) {
			const message = createBaseYandexSessionResponse();
			message.secretKey = object.secretKey ?? "";
			message.expires = object.expires ?? 0;
			return message;
		}
	};
	function bytesFromBase64(b64) {
		if (globalThis.Buffer) return Uint8Array.from(globalThis.Buffer.from(b64, "base64"));
		else {
			const bin = globalThis.atob(b64);
			const arr = new Uint8Array(bin.length);
			for (let i = 0; i < bin.length; ++i) arr[i] = bin.charCodeAt(i);
			return arr;
		}
	}
	function base64FromBytes(arr) {
		if (globalThis.Buffer) return globalThis.Buffer.from(arr).toString("base64");
		else {
			const bin = [];
			arr.forEach((byte) => {
				bin.push(globalThis.String.fromCharCode(byte));
			});
			return globalThis.btoa(bin.join(""));
		}
	}
	function isSet(value) {
		return value !== null && value !== void 0;
	}
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/shared/dist/types/logger.js
	var LoggerLevel$1;
	(function(LoggerLevel) {
		LoggerLevel[LoggerLevel["DEBUG"] = 0] = "DEBUG";
		LoggerLevel[LoggerLevel["INFO"] = 1] = "INFO";
		LoggerLevel[LoggerLevel["WARN"] = 2] = "WARN";
		LoggerLevel[LoggerLevel["ERROR"] = 3] = "ERROR";
		LoggerLevel[LoggerLevel["SILENCE"] = 4] = "SILENCE";
	})(LoggerLevel$1 || (LoggerLevel$1 = {}));
	`${config_default$1.version}`;
	//#endregion
	//#region src/shims/votSharedSecure.ts
	var { componentVersion } = config;
	var utf8Encoder = new TextEncoder();
	function getBrowserCrypto() {
		const cryptoApi = globalThis.crypto ?? (typeof window !== "undefined" ? window.crypto : void 0);
		if (!cryptoApi?.subtle) throw new Error("Web Crypto API is not available in this browser context");
		return cryptoApi;
	}
	async function signHMAC(hashName, hmac, data) {
		const cryptoApi = getBrowserCrypto();
		const key = await cryptoApi.subtle.importKey("raw", utf8Encoder.encode(hmac), {
			name: "HMAC",
			hash: { name: hashName }
		}, false, ["sign", "verify"]);
		return cryptoApi.subtle.sign("HMAC", key, data);
	}
	async function getSignature(body) {
		const signature = await signHMAC("SHA-256", config.hmac, body);
		return new Uint8Array(signature).reduce((result, byte) => result + byte.toString(16).padStart(2, "0"), "");
	}
	async function getSecYaHeaders(secType, session, body, path) {
		const { secretKey, uuid } = session;
		const token = `${uuid}:${path}:${componentVersion}`;
		const tokenSign = await getSignature(utf8Encoder.encode(token));
		if (secType === "Ya-Summary") return {
			[`X-${secType}-Sk`]: secretKey,
			[`X-${secType}-Token`]: `${tokenSign}:${token}`
		};
		const sign = await getSignature(body);
		return {
			[`${secType}-Signature`]: sign,
			[`Sec-${secType}-Sk`]: secretKey,
			[`Sec-${secType}-Token`]: `${tokenSign}:${token}`
		};
	}
	function getUUID() {
		const hexDigits = "0123456789ABCDEF";
		let uuid = "";
		for (let index = 0; index < 32; index += 1) uuid += hexDigits[Math.floor(Math.random() * 16)];
		return uuid;
	}
	var browserSecHeaders = {
		"sec-ch-ua": `"Not;A=Brand";v="8", "Chromium";v="150", "YaBrowser";v="${yandexBrowserMajorMinorVersion}", "Yowser";v="2.5"`,
		"sec-ch-ua-full-version-list": `"Not;A=Brand";v="8.0.0.0", "Chromium";v="${chromiumFullVersion}", "YaBrowser";v="${componentVersion}", "Yowser";v="2.5"`,
		"sec-ch-ua-mobile": "?0",
		"sec-ch-ua-platform": `"Windows"`,
		"Sec-Fetch-Mode": "no-cors"
	};
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/node_modules/@vot.js/shared/dist/data/config.js
	var config_default = {
		host: "api.browser.yandex.ru",
		hostVOT: "vot.toil.cc/v1",
		hostWorker: "vot-worker.toil.cc",
		mediaProxy: "media-proxy.transly.eu.cc",
		userAgent: "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 YaBrowser/26.6.0.0 Safari/537.36",
		componentVersion: "26.6.2.938",
		hmac: "bt8xH3VOlb4mqf0nqAibnDOoiPlXsisf",
		defaultDuration: 310,
		minChunkSize: 5295308,
		loggerLevel: 1,
		version: "2.4.20"
	};
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/node_modules/@vot.js/shared/dist/types/logger.js
	var LoggerLevel;
	(function(LoggerLevel) {
		LoggerLevel[LoggerLevel["DEBUG"] = 0] = "DEBUG";
		LoggerLevel[LoggerLevel["INFO"] = 1] = "INFO";
		LoggerLevel[LoggerLevel["WARN"] = 2] = "WARN";
		LoggerLevel[LoggerLevel["ERROR"] = 3] = "ERROR";
		LoggerLevel[LoggerLevel["SILENCE"] = 4] = "SILENCE";
	})(LoggerLevel || (LoggerLevel = {}));
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/node_modules/@vot.js/shared/dist/utils/logger.js
	var prefix = `[vot.js v${config_default.version}]`;
	function canLog(level) {
		return config_default.loggerLevel <= level;
	}
	function log(...messages) {
		if (!canLog(LoggerLevel.DEBUG)) return;
		console.log(prefix, ...messages);
	}
	function info(...messages) {
		if (!canLog(LoggerLevel.INFO)) return;
		console.info(prefix, ...messages);
	}
	function warn(...messages) {
		if (!canLog(LoggerLevel.WARN)) return;
		console.warn(prefix, ...messages);
	}
	function error(...messages) {
		if (!canLog(LoggerLevel.ERROR)) return;
		console.error(prefix, ...messages);
	}
	var Logger = {
		canLog,
		log,
		info,
		warn,
		error
	};
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/node_modules/@vot.js/shared/dist/utils/utils.js
	async function fetchWithTimeout(url, options = { headers: { "User-Agent": config_default.userAgent } }) {
		const { timeout = 3e3, signal, ...fetchOptions } = options;
		if (!signal && (!timeout || timeout <= 0)) return await fetch(url, fetchOptions);
		const controller = new AbortController();
		const abort = (reason) => {
			if (!controller.signal.aborted) controller.abort(reason);
		};
		if (signal) if (signal.aborted) abort(signal.reason);
		else signal.addEventListener("abort", () => abort(signal.reason), { once: true });
		let timeoutId;
		if (timeout && timeout > 0) timeoutId = setTimeout(() => abort(/* @__PURE__ */ new Error("Fetch timeout")), timeout);
		try {
			return await fetch(url, {
				...fetchOptions,
				signal: controller.signal
			});
		} finally {
			if (timeoutId) clearTimeout(timeoutId);
		}
	}
	function getTimestamp() {
		return Math.floor(Date.now() / 1e3);
	}
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/dist/protobuf.js
	function encodeTranslationRequest(url, duration, requestLang, responseLang, translationHelp, { forceSourceLang = false, wasStream = false, videoTitle = "", bypassCache = false, useLivelyVoice = false, firstRequest = true } = {}) {
		return VideoTranslationRequest.encode({
			url,
			firstRequest,
			duration,
			unknown0: 1,
			language: requestLang,
			forceSourceLang,
			unknown1: 0,
			translationHelp: translationHelp ?? [],
			responseLanguage: responseLang,
			wasStream,
			unknown2: 1,
			unknown3: 2,
			bypassCache,
			useLivelyVoice,
			videoTitle
		}).finish();
	}
	function decodeTranslationResponse(response) {
		return VideoTranslationResponse.decode(new Uint8Array(response));
	}
	function encodeTranslationCacheRequest(url, duration, requestLang, responseLang) {
		return VideoTranslationCacheRequest.encode({
			url,
			duration,
			language: requestLang,
			responseLanguage: responseLang
		}).finish();
	}
	function decodeTranslationCacheResponse(response) {
		return VideoTranslationCacheResponse.decode(new Uint8Array(response));
	}
	function isPartialAudioBuffer(audioBuffer) {
		return "chunkId" in audioBuffer;
	}
	function encodeTranslationAudioRequest(url, translationId, audioBuffer, partialAudio) {
		if (partialAudio && isPartialAudioBuffer(audioBuffer)) return VideoTranslationAudioRequest.encode({
			url,
			translationId,
			partialAudioInfo: {
				...partialAudio,
				audioBuffer
			}
		}).finish();
		return VideoTranslationAudioRequest.encode({
			url,
			translationId,
			audioInfo: audioBuffer
		}).finish();
	}
	function decodeTranslationAudioResponse(response) {
		return VideoTranslationAudioResponse.decode(new Uint8Array(response));
	}
	function encodeSubtitlesRequest(url, requestLang) {
		return SubtitlesRequest.encode({
			url,
			language: requestLang
		}).finish();
	}
	function decodeSubtitlesResponse(response) {
		return SubtitlesResponse.decode(new Uint8Array(response));
	}
	function encodeStreamPingRequest(pingId) {
		return StreamPingRequest.encode({ pingId }).finish();
	}
	function encodeStreamRequest(url, requestLang, responseLang) {
		return StreamTranslationRequest.encode({
			url,
			language: requestLang,
			responseLanguage: responseLang,
			unknown0: 1,
			unknown1: 0
		}).finish();
	}
	function decodeStreamResponse(response) {
		return StreamTranslationResponse.decode(new Uint8Array(response));
	}
	function encodeVideoLangCacheRequest(url, title) {
		return VideoLangCacheRequest.encode({
			url,
			title
		}).finish();
	}
	function decodeVideoLangCacheResponse(response) {
		return VideoLangCacheResponse.decode(new Uint8Array(response));
	}
	var YandexVOTProtobuf = {
		encodeTranslationRequest,
		decodeTranslationResponse,
		encodeTranslationCacheRequest,
		decodeTranslationCacheResponse,
		isPartialAudioBuffer,
		encodeTranslationAudioRequest,
		decodeTranslationAudioResponse,
		encodeSubtitlesRequest,
		decodeSubtitlesResponse,
		encodeStreamPingRequest,
		encodeStreamRequest,
		decodeStreamResponse,
		encodeVideoLangCacheRequest,
		decodeVideoLangCacheResponse
	};
	function encodeSessionRequest(uuid, module) {
		return YandexSessionRequest.encode({
			uuid,
			module
		}).finish();
	}
	function decodeSessionResponse(response) {
		return YandexSessionResponse.decode(new Uint8Array(response));
	}
	var YandexSessionProtobuf = {
		encodeSessionRequest,
		decodeSessionResponse
	};
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/dist/types/yandex.js
	var VideoTranslationStatus;
	(function(VideoTranslationStatus) {
		VideoTranslationStatus[VideoTranslationStatus["FAILED"] = 0] = "FAILED";
		VideoTranslationStatus[VideoTranslationStatus["FINISHED"] = 1] = "FINISHED";
		VideoTranslationStatus[VideoTranslationStatus["WAITING"] = 2] = "WAITING";
		VideoTranslationStatus[VideoTranslationStatus["LONG_WAITING"] = 3] = "LONG_WAITING";
		VideoTranslationStatus[VideoTranslationStatus["PART_CONTENT"] = 5] = "PART_CONTENT";
		VideoTranslationStatus[VideoTranslationStatus["AUDIO_REQUESTED"] = 6] = "AUDIO_REQUESTED";
		VideoTranslationStatus[VideoTranslationStatus["SESSION_REQUIRED"] = 7] = "SESSION_REQUIRED";
	})(VideoTranslationStatus || (VideoTranslationStatus = {}));
	var AudioDownloadType;
	(function(AudioDownloadType) {
		AudioDownloadType["WEB_API_VIDEO_SRC_FROM_IFRAME"] = "web_api_video_src_from_iframe";
		AudioDownloadType["WEB_API_VIDEO_SRC"] = "web_api_video_src";
		AudioDownloadType["WEB_API_GET_ALL_GENERATING_URLS_DATA_FROM_IFRAME"] = "web_api_get_all_generating_urls_data_from_iframe";
		AudioDownloadType["WEB_API_GET_ALL_GENERATING_URLS_DATA_FROM_IFRAME_TMP_EXP"] = "web_api_get_all_generating_urls_data_from_iframe_tmp_exp";
		AudioDownloadType["WEB_API_REPLACED_FETCH_INSIDE_IFRAME"] = "web_api_replaced_fetch_inside_iframe";
		AudioDownloadType["ANDROID_API"] = "android_api";
		AudioDownloadType["WEB_API_SLOW"] = "web_api_slow";
		AudioDownloadType["WEB_API_STEAL_SIG_AND_N"] = "web_api_steal_sig_and_n";
		AudioDownloadType["WEB_API_COMBINED"] = "web_api_get_all_generating_urls_data_from_iframe,web_api_steal_sig_and_n";
	})(AudioDownloadType || (AudioDownloadType = {}));
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/dist/types/service.js
	var VideoService;
	(function(VideoService) {
		VideoService["custom"] = "custom";
		VideoService["directlink"] = "custom";
		VideoService["youtube"] = "youtube";
		VideoService["preservetube"] = "preservetube";
		VideoService["piped"] = "piped";
		VideoService["invidious"] = "invidious";
		VideoService["niconico"] = "niconico";
		VideoService["vk"] = "vk";
		VideoService["nine_gag"] = "nine_gag";
		VideoService["gag"] = "nine_gag";
		VideoService["twitch"] = "twitch";
		VideoService["proxitok"] = "proxitok";
		VideoService["tiktok"] = "tiktok";
		VideoService["vimeo"] = "vimeo";
		VideoService["xvideos"] = "xvideos";
		VideoService["xhamster"] = "xhamster";
		VideoService["spankbang"] = "spankbang";
		VideoService["rule34video"] = "rule34video";
		VideoService["picarto"] = "picarto";
		VideoService["olympicsreplay"] = "olympics_replay";
		VideoService["pornhub"] = "pornhub";
		VideoService["twitter"] = "twitter";
		VideoService["x"] = "twitter";
		VideoService["rumble"] = "rumble";
		VideoService["facebook"] = "facebook";
		VideoService["rutube"] = "rutube";
		VideoService["coub"] = "coub";
		VideoService["bilibili"] = "bilibili";
		VideoService["mail_ru"] = "mailru";
		VideoService["mailru"] = "mailru";
		VideoService["bitchute"] = "bitchute";
		VideoService["eporner"] = "eporner";
		VideoService["peertube"] = "peertube";
		VideoService["dailymotion"] = "dailymotion";
		VideoService["trovo"] = "trovo";
		VideoService["yandexdisk"] = "yandexdisk";
		VideoService["ok_ru"] = "okru";
		VideoService["okru"] = "okru";
		VideoService["googledrive"] = "googledrive";
		VideoService["bannedvideo"] = "bannedvideo";
		VideoService["weverse"] = "weverse";
		VideoService["weibo"] = "weibo";
		VideoService["newgrounds"] = "newgrounds";
		VideoService["egghead"] = "egghead";
		VideoService["youku"] = "youku";
		VideoService["archive"] = "archive";
		VideoService["kodik"] = "kodik";
		VideoService["patreon"] = "patreon";
		VideoService["reddit"] = "reddit";
		VideoService["kick"] = "kick";
		VideoService["apple_developer"] = "apple_developer";
		VideoService["appledeveloper"] = "apple_developer";
		VideoService["epicgames"] = "epicgames";
		VideoService["odysee"] = "odysee";
		VideoService["coursehunterLike"] = "coursehunterLike";
		VideoService["sap"] = "sap";
		VideoService["watchpornto"] = "watchpornto";
		VideoService["jove"] = "jove";
		VideoService["linkedin"] = "linkedin";
		VideoService["incestflix"] = "incestflix";
		VideoService["porntn"] = "porntn";
		VideoService["dzen"] = "dzen";
		VideoService["bunnystream"] = "bunnystream";
		VideoService["cloudflarestream"] = "cloudflarestream";
		VideoService["loom"] = "loom";
		VideoService["rtnews"] = "rtnews";
		VideoService["bitview"] = "bitview";
		VideoService["thisvid"] = "thisvid";
		VideoService["ign"] = "ign";
		VideoService["noodlemagazine"] = "noodlemagazine";
		VideoService["zdf"] = "zdf";
		VideoService["bunkr"] = "bunkr";
		VideoService["imdb"] = "imdb";
		VideoService["telegram"] = "telegram";
	})(VideoService || (VideoService = {}));
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/dist/utils/vot.js
	function convertVOT(service, videoId, url) {
		if (service === VideoService.patreon) return {
			service: "mux",
			videoId: new URL(url).pathname.slice(1)
		};
		return {
			service,
			videoId
		};
	}
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/core/dist/client.js
	var VOTJSError = class extends Error {
		constructor(message, data = void 0) {
			super(message);
			_defineProperty(this, "data", void 0);
			this.data = data;
			this.name = "VOTJSError";
		}
	};
	var MinimalClient = class {
		constructor({ host = config.host, fetchFn = fetchWithTimeout, fetchOpts = {}, headers = {} } = {}) {
			_defineProperty(this, "host", void 0);
			_defineProperty(this, "schema", void 0);
			_defineProperty(this, "fetch", void 0);
			_defineProperty(this, "fetchOpts", void 0);
			_defineProperty(this, "sessions", {});
			_defineProperty(this, "userAgent", config.userAgent);
			_defineProperty(this, "headers", {
				"User-Agent": this.userAgent,
				Accept: "application/x-protobuf",
				"Accept-Language": "en",
				"Content-Type": "application/x-protobuf",
				Pragma: "no-cache",
				"Cache-Control": "no-cache"
			});
			_defineProperty(this, "hostSchemaRe", /(http(s)?):\/\//);
			const schema = this.hostSchemaRe.exec(host)?.[1];
			this.host = schema ? host.replace(`${schema}://`, "") : host;
			this.schema = schema ?? "https";
			this.fetch = fetchFn;
			this.fetchOpts = fetchOpts;
			this.headers = {
				...this.headers,
				...headers
			};
		}
		async request(path, body, headers = {}, method = "POST") {
			const options = this.getOpts(new Blob([body]), headers, method);
			try {
				const res = await this.fetch(`${this.schema}://${this.host}${path}`, options);
				const data = await res.arrayBuffer();
				return {
					success: res.status === 200,
					data
				};
			} catch (err) {
				return {
					success: false,
					data: err?.message
				};
			}
		}
		async requestJSON(path, body = null, headers = {}, method = "POST") {
			const options = this.getOpts(body, {
				"Content-Type": "application/json",
				...headers
			}, method);
			try {
				const res = await this.fetch(`${this.schema}://${this.host}${path}`, options);
				const data = await res.json();
				return {
					success: res.status === 200,
					data
				};
			} catch (err) {
				return {
					success: false,
					data: err?.message
				};
			}
		}
		getOpts(body, headers = {}, method = "POST") {
			return {
				method,
				headers: {
					...this.headers,
					...headers
				},
				body,
				...this.fetchOpts
			};
		}
		async getSession(module) {
			const timestamp = getTimestamp();
			const session = this.sessions[module];
			if (session && session.timestamp + session.expires > timestamp) return session;
			const { secretKey, expires, uuid } = await this.createSession(module);
			this.sessions[module] = {
				secretKey,
				expires,
				timestamp,
				uuid
			};
			return this.sessions[module];
		}
		async createSession(module) {
			const uuid = getUUID();
			const body = YandexSessionProtobuf.encodeSessionRequest(uuid, module);
			const res = await this.request("/session/create", body, { "Vtrans-Signature": await getSignature(body) });
			if (!res.success) throw new VOTJSError("Failed to request create session", res);
			return {
				...YandexSessionProtobuf.decodeSessionResponse(res.data),
				uuid
			};
		}
	};
	var VOTClient$2 = class extends MinimalClient {
		isCustomLink(url) {
			return !!(/\.(m3u8|m4(a|v)|mpd)/.exec(url) ?? /^https:\/\/cdn\.qstv\.on\.epicgames\.com/.exec(url));
		}
		constructor({ host, hostVOT = config.hostVOT, fetchFn, fetchOpts, requestLang = "en", responseLang = "ru", apiToken, headers } = {}) {
			super({
				host,
				fetchFn,
				fetchOpts,
				headers
			});
			_defineProperty(this, "hostVOT", void 0);
			_defineProperty(this, "schemaVOT", void 0);
			_defineProperty(this, "apiToken", void 0);
			_defineProperty(this, "requestLang", void 0);
			_defineProperty(this, "responseLang", void 0);
			_defineProperty(this, "paths", {
				videoTranslation: "/video-translation/translate",
				videoTranslationFailAudio: "/video-translation/fail-audio-js",
				videoTranslationAudio: "/video-translation/audio",
				videoTranslationCache: "/video-translation/cache",
				videoSubtitles: "/video-subtitles/get-subtitles",
				streamPing: "/stream-translation/ping-stream",
				streamTranslation: "/stream-translation/translate-stream"
			});
			_defineProperty(this, "headersVOT", {
				"User-Agent": `vot.js/${config.version}`,
				"Content-Type": "application/json",
				Pragma: "no-cache",
				"Cache-Control": "no-cache"
			});
			const schemaVOT = this.hostSchemaRe.exec(hostVOT)?.[1];
			this.hostVOT = schemaVOT ? hostVOT.replace(`${schemaVOT}://`, "") : hostVOT;
			this.schemaVOT = schemaVOT ?? "https";
			this.requestLang = requestLang;
			this.responseLang = responseLang;
			this.apiToken = apiToken;
		}
		get apiTokenHeader() {
			if (!this.apiToken) return {};
			return { Authorization: `OAuth ${this.apiToken}` };
		}
		async requestVOT(path, body, headers = {}) {
			const options = this.getOpts(JSON.stringify(body), {
				...this.headersVOT,
				...headers
			});
			try {
				const res = await this.fetch(`${this.schemaVOT}://${this.hostVOT}${path}`, options);
				const data = await res.json();
				return {
					success: res.status === 200,
					data
				};
			} catch (err) {
				return {
					success: false,
					data: err?.message
				};
			}
		}
		async translateVideoYAImpl({ videoData, requestLang = this.requestLang, responseLang = this.responseLang, translationHelp = null, headers = {}, extraOpts = {}, shouldSendFailedAudio = true }) {
			const { url, duration = config.defaultDuration } = videoData;
			const session = await this.getSession("video-translation");
			const body = YandexVOTProtobuf.encodeTranslationRequest(url, duration, requestLang, responseLang, translationHelp, extraOpts);
			const path = this.paths.videoTranslation;
			const vtransHeaders = await getSecYaHeaders("Vtrans", session, body, path);
			const apiTokenHeader = extraOpts.useLivelyVoice ? this.apiTokenHeader : {};
			const res = await this.request(path, body, {
				...vtransHeaders,
				...apiTokenHeader,
				...headers
			});
			if (!res.success) throw new VOTJSError("Failed to request video translation", res);
			const translationData = YandexVOTProtobuf.decodeTranslationResponse(res.data);
			Logger.log("translateVideo", translationData);
			const { status, translationId } = translationData;
			switch (status) {
				case VideoTranslationStatus.FAILED: throw new VOTJSError("Yandex couldn't translate video", translationData);
				case VideoTranslationStatus.FINISHED:
				case VideoTranslationStatus.PART_CONTENT:
					if (!translationData.url) throw new VOTJSError("Audio link wasn't received from Yandex response", translationData);
					return {
						translationId,
						translated: true,
						url: translationData.url,
						status,
						remainingTime: translationData.remainingTime ?? -1
					};
				case VideoTranslationStatus.WAITING:
				case VideoTranslationStatus.LONG_WAITING: return {
					translationId,
					translated: false,
					status,
					remainingTime: translationData.remainingTime ?? -1
				};
				case VideoTranslationStatus.AUDIO_REQUESTED:
					if (url.startsWith("https://youtu.be/") && shouldSendFailedAudio) {
						await this.requestVtransFailAudio(url);
						await this.requestVtransAudio(url, translationData.translationId, {
							audioFile: /* @__PURE__ */ new Uint8Array(),
							fileId: AudioDownloadType.WEB_API_GET_ALL_GENERATING_URLS_DATA_FROM_IFRAME
						});
						return await this.translateVideoYAImpl({
							videoData,
							requestLang,
							responseLang,
							translationHelp,
							headers,
							shouldSendFailedAudio: false
						});
					}
					return {
						translationId,
						translated: false,
						status,
						remainingTime: translationData.remainingTime ?? -1
					};
				case VideoTranslationStatus.SESSION_REQUIRED: throw new VOTJSError("Yandex auth required to translate video. See docs for more info", translationData);
				default:
					Logger.error("Unknown response", translationData);
					throw new VOTJSError("Unknown response from Yandex", translationData);
			}
		}
		async translateVideoVOTImpl({ url, videoId, service, requestLang = this.requestLang, responseLang = this.responseLang, headers = {}, provider = "yandex" }) {
			const votData = convertVOT(service, videoId, url);
			const res = await this.requestVOT(this.paths.videoTranslation, {
				provider,
				service: votData.service,
				video_id: votData.videoId,
				from_lang: requestLang,
				to_lang: responseLang,
				raw_video: url
			}, { ...headers });
			if (!res.success) throw new VOTJSError("Failed to request video translation", res);
			const translationData = res.data;
			switch (translationData.status) {
				case "failed": throw new VOTJSError("Yandex couldn't translate video", translationData);
				case "success":
					if (!translationData.translated_url) throw new VOTJSError("Audio link wasn't received from VOT response", translationData);
					return {
						translationId: String(translationData.id),
						translated: true,
						url: translationData.translated_url,
						status: 1,
						remainingTime: -1
					};
				case "waiting": return {
					translationId: "",
					translated: false,
					remainingTime: translationData.remaining_time,
					status: 2,
					message: translationData.message
				};
			}
		}
		async requestVtransFailAudio(url) {
			const res = await this.requestJSON(this.paths.videoTranslationFailAudio, JSON.stringify({ video_url: url }), void 0, "PUT");
			if (!res.data || typeof res.data === "string" || res.data.status !== 1) throw new VOTJSError("Failed to request to fake video translation fail audio js", res);
			return res;
		}
		async requestVtransAudio(url, translationId, audioBuffer, partialAudio, headers = {}) {
			const session = await this.getSession("video-translation");
			let body;
			if (YandexVOTProtobuf.isPartialAudioBuffer(audioBuffer)) {
				if (!partialAudio) throw new VOTJSError("Partial audio metadata is required for partial audio buffer", audioBuffer);
				body = YandexVOTProtobuf.encodeTranslationAudioRequest(url, translationId, audioBuffer, partialAudio);
			} else body = YandexVOTProtobuf.encodeTranslationAudioRequest(url, translationId, audioBuffer, void 0);
			const path = this.paths.videoTranslationAudio;
			const vtransHeaders = await getSecYaHeaders("Vtrans", session, body, path);
			const res = await this.request(path, body, {
				...vtransHeaders,
				...headers
			}, "PUT");
			if (!res.success) throw new VOTJSError("Failed to request video translation audio", res);
			return YandexVOTProtobuf.decodeTranslationAudioResponse(res.data);
		}
		async translateVideoCache({ videoData, requestLang = this.requestLang, responseLang = this.responseLang, headers = {} }) {
			const { url, duration = config.defaultDuration } = videoData;
			const session = await this.getSession("video-translation");
			const body = YandexVOTProtobuf.encodeTranslationCacheRequest(url, duration, requestLang, responseLang);
			const path = this.paths.videoTranslationCache;
			const vtransHeaders = await getSecYaHeaders("Vtrans", session, body, path);
			const res = await this.request(path, body, {
				...vtransHeaders,
				...headers
			}, "POST");
			if (!res.success) throw new VOTJSError("Failed to request video translation cache", res);
			return YandexVOTProtobuf.decodeTranslationCacheResponse(res.data);
		}
		async translateVideo({ videoData, requestLang = this.requestLang, responseLang = this.responseLang, translationHelp = null, headers = {}, extraOpts = {}, shouldSendFailedAudio = true }) {
			const { url, videoId, host } = videoData;
			return this.isCustomLink(url) ? await this.translateVideoVOTImpl({
				url,
				videoId,
				service: host,
				requestLang,
				responseLang,
				headers,
				provider: extraOpts.useLivelyVoice ? "yandex_lively" : "yandex"
			}) : await this.translateVideoYAImpl({
				videoData,
				requestLang,
				responseLang,
				translationHelp,
				headers,
				extraOpts,
				shouldSendFailedAudio
			});
		}
		async getSubtitlesYAImpl({ videoData, requestLang = this.requestLang, headers = {} }) {
			const { url } = videoData;
			const session = await this.getSession("video-translation");
			const body = YandexVOTProtobuf.encodeSubtitlesRequest(url, requestLang);
			const path = this.paths.videoSubtitles;
			const vsubsHeaders = await getSecYaHeaders("Vsubs", session, body, path);
			const res = await this.request(path, body, {
				...vsubsHeaders,
				...headers
			});
			if (!res.success) throw new VOTJSError("Failed to request video subtitles", res);
			const subtitlesData = YandexVOTProtobuf.decodeSubtitlesResponse(res.data);
			const subtitles = subtitlesData.subtitles.map((subtitle) => {
				const { language, url, translatedLanguage, translatedUrl } = subtitle;
				return {
					language,
					url,
					translatedLanguage,
					translatedUrl
				};
			});
			return {
				waiting: subtitlesData.waiting,
				subtitles
			};
		}
		async getSubtitlesVOTImpl({ url, videoId, service, headers = {} }) {
			const votData = convertVOT(service, videoId, url);
			const res = await this.requestVOT(this.paths.videoSubtitles, {
				provider: "yandex",
				service: votData.service,
				video_id: votData.videoId
			}, headers);
			if (!res.success) throw new VOTJSError("Failed to request video subtitles", res);
			const subtitlesData = res.data;
			return {
				waiting: false,
				subtitles: subtitlesData.reduce((result, subtitle) => {
					if (!subtitle.lang_from) return result;
					const originalSubtitle = subtitlesData.find((sub) => sub.lang === subtitle.lang_from);
					if (!originalSubtitle) return result;
					result.push({
						language: originalSubtitle.lang,
						url: originalSubtitle.subtitle_url,
						translatedLanguage: subtitle.lang,
						translatedUrl: subtitle.subtitle_url
					});
					return result;
				}, [])
			};
		}
		async getSubtitles({ videoData, requestLang = this.requestLang, headers = {} }) {
			const { url, videoId, host } = videoData;
			return this.isCustomLink(url) ? await this.getSubtitlesVOTImpl({
				url,
				videoId,
				service: host,
				headers
			}) : await this.getSubtitlesYAImpl({
				videoData,
				requestLang,
				headers
			});
		}
		async pingStream({ pingId, headers = {} }) {
			const session = await this.getSession("video-translation");
			const body = YandexVOTProtobuf.encodeStreamPingRequest(pingId);
			const path = this.paths.streamPing;
			const vtransHeaders = await getSecYaHeaders("Vtrans", session, body, path);
			const res = await this.request(path, body, {
				...vtransHeaders,
				...headers
			});
			if (!res.success) throw new VOTJSError("Failed to request stream ping", res);
			return true;
		}
		async translateStream({ videoData, requestLang = this.requestLang, responseLang = this.responseLang, headers = {} }) {
			const { url } = videoData;
			if (this.isCustomLink(url)) throw new VOTJSError("Unsupported video URL for getting stream translation");
			const session = await this.getSession("video-translation");
			const body = YandexVOTProtobuf.encodeStreamRequest(url, requestLang, responseLang);
			const path = this.paths.streamTranslation;
			const vtransHeaders = await getSecYaHeaders("Vtrans", session, body, path);
			const res = await this.request(path, body, {
				...vtransHeaders,
				...headers
			});
			if (!res.success) throw new VOTJSError("Failed to request stream translation", res);
			const translateResponse = YandexVOTProtobuf.decodeStreamResponse(res.data);
			const interval = translateResponse.interval;
			switch (interval) {
				case StreamInterval.NO_CONNECTION:
				case StreamInterval.TRANSLATING: return {
					translated: false,
					interval,
					message: interval === StreamInterval.NO_CONNECTION ? "streamNoConnectionToServer" : "translationTakeFewMinutes"
				};
				case StreamInterval.STREAMING:
					if (translateResponse.pingId === void 0) throw new VOTJSError("Stream ping id wasn't received from Yandex response", translateResponse);
					return {
						translated: true,
						interval,
						pingId: translateResponse.pingId,
						result: translateResponse.translatedInfo
					};
				default:
					Logger.error("Unknown response", translateResponse);
					throw new VOTJSError("Unknown response from Yandex", translateResponse);
			}
		}
	};
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/ext/dist/client.js
	var VOTClient$1 = class extends VOTClient$2 {
		constructor(opts) {
			super(opts);
			this.headers = {
				...browserSecHeaders,
				...this.headers
			};
		}
	};
	//#endregion
	//#region src/utils/errors.ts
	/**
	* Small error helpers used across the project.
	*/
	function stringifyUnknownObject(value) {
		const seen = /* @__PURE__ */ new WeakSet();
		try {
			return JSON.stringify(value, (_key, currentValue) => {
				if (typeof currentValue !== "object" || currentValue === null) return currentValue;
				if (seen.has(currentValue)) return "[Circular]";
				seen.add(currentValue);
				return currentValue;
			}) ?? null;
		} catch {
			return null;
		}
	}
	function toErrorMessage(error, fallback = "Unknown error") {
		if (error instanceof Error) return error.message || fallback;
		if (typeof error === "string") return error || fallback;
		if (error === null || error === void 0) return fallback;
		if (typeof error === "object") {
			const anyErr = error;
			if (typeof anyErr?.data?.message === "string" && anyErr.data.message) return anyErr.data.message;
			if (typeof anyErr?.error?.message === "string" && anyErr.error.message) return anyErr.error.message;
			if (typeof anyErr?.message === "string" && anyErr.message) return anyErr.message;
			const serialized = stringifyUnknownObject(error);
			if (serialized && serialized !== "{}") return serialized;
			const ctorName = error.constructor?.name;
			return ctorName ? `[${ctorName}]` : fallback;
		}
		if (typeof error === "number" || typeof error === "boolean" || typeof error === "bigint") return `${error}`;
		if (typeof error === "symbol") return error.description ? `Symbol(${error.description})` : "Symbol";
		if (typeof error === "function") return error.name ? `[Function ${error.name}]` : "[Function]";
		return fallback;
	}
	function isAbortError(err) {
		const anyErr = err;
		return typeof DOMException !== "undefined" && anyErr instanceof DOMException && anyErr.name === "AbortError" || anyErr instanceof Error && anyErr.name === "AbortError" || anyErr?.message === "AbortError";
	}
	/**
	* Creates a canonical AbortError instance. Prefer DOMException when available.
	*
	* Note: This is intentionally not coupled to AbortSignal.reason to avoid
	* surfacing string/opaque abort reasons as user-facing "errors".
	*/
	function makeAbortError(message = "Aborted") {
		try {
			return new DOMException(message, "AbortError");
		} catch {
			const err = new Error(message);
			err.name = "AbortError";
			return err;
		}
	}
	//#endregion
	//#region src/client.ts
	function getResponseHeadersObject(headers) {
		try {
			return Object.fromEntries(headers.entries());
		} catch {
			return;
		}
	}
	function parseJsonText(text) {
		if (!text) return;
		try {
			return JSON.parse(text);
		} catch {
			return;
		}
	}
	async function buildBinaryResponseResult(res) {
		const responseTextPromise = res.clone().text().catch(() => void 0);
		const data = await res.arrayBuffer();
		const responseText = await responseTextPromise;
		return {
			success: res.status === 200,
			status: res.status,
			headers: getResponseHeadersObject(res.headers),
			responseText,
			responseJson: parseJsonText(responseText),
			data
		};
	}
	function buildRequestErrorResult(error) {
		const err = error;
		return {
			success: false,
			status: void 0,
			headers: void 0,
			responseText: void 0,
			responseJson: void 0,
			errorCode: typeof err?.name === "string" ? err.name : void 0,
			errorMessage: typeof err?.message === "string" ? err.message : String(error ?? ""),
			data: typeof err?.message === "string" ? err.message : String(error ?? "")
		};
	}
	var VOTClient = class extends VOTClient$1 {
		async request(path, body, headers = {}, method = "POST") {
			const options = this.getOpts(new Blob([new Uint8Array(body)]), headers, method);
			try {
				return await buildBinaryResponseResult(await this.fetch(`${this.schema}://${this.host}${path}`, options));
			} catch (error) {
				if (isAbortError(error)) throw makeAbortError();
				console.error("[FORK] request failed:", error);
				return buildRequestErrorResult(error);
			}
		}
		async createSession(module) {
			const uuid = getUUID();
			const body = YandexSessionProtobuf.encodeSessionRequest(uuid, module);
			const res = await this.request("/session/create", body, { "Vtrans-Signature": await getSignature(body) });
			if (!res.success) {
				console.error("[FORK] createSession failed:", res);
				throw new VOTJSError("Failed to request create session", res);
			}
			return {
				...YandexSessionProtobuf.decodeSessionResponse(res.data),
				uuid
			};
		}
	};
	//#endregion
	//#region ../../voice-over-translation-direct — копия (3)/node_modules/@vot.js/shared/dist/data/consts.js
	var availableLangs = [
		"auto",
		"ru",
		"en",
		"zh",
		"ko",
		"lt",
		"lv",
		"ar",
		"fr",
		"it",
		"es",
		"de",
		"ja"
	];
	var availableTTS = [
		"ru",
		"en",
		"kk"
	];
	//#endregion
	//#region src/core/customResolvers/ccc.ts
	function normalizeCccUrl(input) {
		const match = /^https:\/\/media\.ccc\.de(?::443)?\/v\/([a-z0-9][a-z0-9_-]*)\/?(?:[?#].*)?$/i.exec(input);
		return match ? `https://media.ccc.de/v/${match[1]}` : null;
	}
	var CccHelper = class {
		static getVideoData(pageUrl, duration, title) {
			const url = normalizeCccUrl(pageUrl);
			return url ? {
				host: "custom",
				url,
				videoId: url,
				duration,
				title,
				isStream: false
			} : null;
		}
	};
	//#endregion
	//#region src/runtime/android/engine.ts
	var MAX_WAIT_MS = 1800 * 1e3;
	var RETRY_POLL_MS = 5e3;
	var MAX_RETRY_POLL_MS = 3e4;
	var ReprocessNotAccepted = class extends Error {
		constructor() {
			super("The service returned ready audio without confirming a new translation job");
		}
	};
	var SourceAudioUnsupported = class extends Error {
		constructor() {
			super("Source audio upload for this service is not supported on Android yet");
		}
	};
	function videoReference(input) {
		const service = input.service ?? "youtube";
		if (service === "youtube" && /^[A-Za-z0-9_-]{11}$/.test(input.videoId)) return {
			host: VideoService.youtube,
			url: `https://youtu.be/${input.videoId}`,
			videoId: input.videoId
		};
		if (service === "ccc") {
			const ccc = CccHelper.getVideoData(input.pageUrl ?? "");
			if (ccc && ccc.videoId === input.videoId) return {
				host: VideoService.custom,
				url: ccc.url,
				videoId: ccc.videoId
			};
		}
		if (service === "peertube") {
			const match = /^https:\/\/([a-z0-9](?:[a-z0-9.-]*[a-z0-9])?)(?::443)?\/(?:w\/|videos\/(?:watch\/|embed\/)?)([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}|[1-9A-HJ-NP-Za-km-z]{22})\/?(?:[?#].*)?$/i.exec(input.pageUrl ?? "");
			const host = match?.[1].toLowerCase();
			const id = match?.[2];
			if (host?.includes(".") && !host.endsWith(".local") && !/^[0-9.]+$/.test(host) && id && (id.includes("-") || /^[1-9A-HJ-NP-Za-km-z]{22}$/.test(id))) {
				const normalizedId = id.includes("-") ? id.toLowerCase() : id;
				if (normalizedId === input.videoId) {
					const videoId = `/videos/watch/${normalizedId}`;
					return {
						host: VideoService.peertube,
						url: `https://${host}${videoId}`,
						videoId
					};
				}
			}
		}
		throw new Error("A supported YouTube, HTTPS PeerTube or media.ccc.de page is required");
	}
	function requestErrorData(error) {
		return error?.data;
	}
	function safeErrorDetail(error) {
		const data = requestErrorData(error);
		return [
			toErrorMessage(error),
			data?.status ? `HTTP ${data.status}` : void 0,
			data?.errorMessage,
			typeof data?.responseJson?.error === "string" ? data.responseJson.error : void 0
		].filter(Boolean).join("; ").replace(/OAuth\s+\S+/gi, "OAuth [redacted]").replace(/https?:\/\/\S+/g, "[URL]").slice(0, 300);
	}
	function isRetryablePollError(error) {
		const data = requestErrorData(error);
		if (data?.status !== void 0) return [
			400,
			408,
			429
		].includes(data.status) || data.status >= 500 && data.status < 600;
		return typeof data?.errorMessage === "string" && /timeout|timed out|network|connect|host|socket|IOException/i.test(data.errorMessage);
	}
	function pollRetryDelay(error, failures) {
		const data = requestErrorData(error);
		const backoff = Math.min(MAX_RETRY_POLL_MS, RETRY_POLL_MS * 2 ** Math.min(failures, 3));
		const value = Object.entries(data?.headers ?? {}).find(([name]) => name.toLowerCase() === "retry-after")?.[1];
		const serverDelay = value ? /^\d+$/.test(value) ? Number(value) * 1e3 : Date.parse(value) - Date.now() : 0;
		return Math.max(backoff, data?.status === 429 ? MAX_RETRY_POLL_MS : 0, Number.isFinite(serverDelay) && serverDelay > 0 ? serverDelay : 0);
	}
	async function uploadAudio(client, url, translationId) {
		native.progress("connecting", -1);
		const source = JSON.parse(await native.downloadAudio());
		native.progress("uploading", -1, 0, source.chunks);
		for (let replay = 0; replay < 2; replay += 1) for (let index = 0; index < source.chunks; index += 1) {
			const bytes = native.readAudioChunk(index);
			native.progress("uploading", -1, index, source.chunks);
			let response;
			for (let attempt = 0; attempt < 3; attempt += 1) try {
				response = await client.requestVtransAudio(url, translationId, {
					audioFile: new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength),
					chunkId: index
				}, {
					audioPartsLength: source.chunks,
					fileId: source.fileId,
					version: 1
				});
				break;
			} catch (error) {
				if (attempt === 2) throw error;
				await native.sleep(2e3 * (attempt + 1));
			}
			if (response?.status === 2 && response.remainingChunks.length === 0) {
				native.progress("uploading", -1, source.chunks, source.chunks);
				return;
			}
			if (response?.status !== 1 && response?.status !== 2) throw new Error("Source audio upload was rejected");
		}
		throw new Error("Source audio upload was not confirmed");
	}
	async function translate(inputJson) {
		try {
			const input = JSON.parse(inputJson);
			const reference = videoReference(input);
			if (input.debug && input.service === "ccc") {
				native.log(`[FORK][ccc] translation request host: ${reference.host}`);
				native.log(`[FORK][ccc] translation request url: ${reference.url}`);
			}
			if (!Number.isFinite(input.duration) || input.duration <= 0) throw new Error("A finite video is required");
			if (!availableLangs.includes(input.requestLang) || !availableTTS.includes(input.responseLang)) throw new Error("Unsupported translation language");
			if (input.useLivelyVoice && (!input.apiToken || input.responseLang !== "ru")) throw new Error("Lively voices require Yandex login and Russian target language");
			if (!input.apiBaseUrl) throw new Error("VOT API endpoint was not provided");
			const client = new VOTClient({
				host: input.apiBaseUrl,
				fetchFn: androidFetch,
				apiToken: input.apiToken
			});
			const url = reference.url;
			const deadline = Date.now() + MAX_WAIT_MS;
			let jobAccepted = false;
			let consecutivePollFailures = 0;
			let lastRemainingTime = -1;
			let uploadedTranslationId;
			let reprocessing = input.bypassCache ?? false;
			let legacyKick = false;
			native.progress(reprocessing ? "reprocessing" : "requesting", -1);
			while (Date.now() < deadline) {
				if (jobAccepted) native.progress("checking", lastRemainingTime);
				let response;
				try {
					response = await client.translateVideo({
						videoData: {
							...reference,
							title: input.title,
							duration: input.duration + (legacyKick && reprocessing ? 300 : 0)
						},
						requestLang: input.requestLang,
						responseLang: input.responseLang,
						extraOpts: {
							firstRequest: true,
							videoTitle: input.title,
							useLivelyVoice: input.useLivelyVoice ?? false,
							bypassCache: reprocessing && !legacyKick,
							wasStream: legacyKick && reprocessing,
							forceSourceLang: legacyKick && reprocessing ? false : input.forceSourceLang ?? false
						},
						shouldSendFailedAudio: false
					});
				} catch (error) {
					if (reprocessing && !legacyKick && !jobAccepted && requestErrorData(error)?.status === VideoTranslationStatus.FAILED) {
						legacyKick = true;
						native.progress("reprocessing", -1);
						continue;
					}
					if (!jobAccepted || !isRetryablePollError(error)) throw error;
					const wait = Math.min(pollRetryDelay(error, consecutivePollFailures++), deadline - Date.now());
					if (wait <= 0) break;
					native.progress("retrying", lastRemainingTime, 0, -1, safeErrorDetail(error), Math.ceil(wait / 1e3));
					await native.sleep(wait);
					continue;
				}
				jobAccepted = true;
				consecutivePollFailures = 0;
				if (response.translated && response.status === VideoTranslationStatus.FINISHED) {
					if (reprocessing && !uploadedTranslationId) {
						if (legacyKick) throw new ReprocessNotAccepted();
						legacyKick = true;
						jobAccepted = false;
						native.progress("reprocessing", -1);
						continue;
					}
					return JSON.stringify({
						success: true,
						url: response.url
					});
				}
				if (response.status === VideoTranslationStatus.AUDIO_REQUESTED) {
					if (reference.host !== VideoService.youtube) throw new SourceAudioUnsupported();
					if (!response.translationId) throw new Error("Translation ID was not received");
					if (uploadedTranslationId !== response.translationId) {
						await uploadAudio(client, url, response.translationId);
						uploadedTranslationId = response.translationId;
						if (!legacyKick) reprocessing = false;
						native.progress("checking", lastRemainingTime);
						continue;
					}
					native.progress("checking", lastRemainingTime);
					await native.sleep(Math.max(0, Math.min(5e3, deadline - Date.now())));
					continue;
				}
				if (response.status === VideoTranslationStatus.WAITING || response.status === VideoTranslationStatus.LONG_WAITING) reprocessing = false;
				lastRemainingTime = response.remainingTime;
				native.progress("waiting", response.remainingTime);
				await native.sleep(Math.max(0, Math.min(deadline - Date.now(), 3e4, Math.max(5e3, response.remainingTime * 1e3))));
			}
			throw new Error("Translation timed out after 30 minutes");
		} catch (error) {
			return JSON.stringify({
				success: false,
				error: safeErrorDetail(error),
				...error instanceof ReprocessNotAccepted ? { errorCode: "REPROCESS_NOT_ACCEPTED" } : {},
				...error instanceof SourceAudioUnsupported ? { errorCode: "SOURCE_AUDIO_UNSUPPORTED" } : {}
			});
		}
	}
	//#endregion
	exports.translate = translate;
	return exports;
})({});
