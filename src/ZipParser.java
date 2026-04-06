import java.util.*;

/**
 * ZipParser
 * Minimal ZIP file parser written in pure J2ME (CLDC 1.0/1.1).
 * java.util.zip is NOT available in CLDC, so we parse the binary format manually.
 *
 * Supports: stored (method=0) and deflated (method=8) entries.
 * For deflated entries, we use a tiny pure-Java Inflater.
 *
 * ZIP local file header layout (little-endian):
 *   offset  0  sig   4 bytes  0x50 0x4B 0x03 0x04
 *   offset  4  ver   2 bytes
 *   offset  6  flag  2 bytes
 *   offset  8  meth  2 bytes  0=stored, 8=deflated
 *   offset 10  mtime 2 bytes
 *   offset 12  mdate 2 bytes
 *   offset 14  crc32 4 bytes
 *   offset 18  csz   4 bytes  compressed size
 *   offset 22  usz   4 bytes  uncompressed size
 *   offset 26  fnl   2 bytes  filename length
 *   offset 28  exl   2 bytes  extra field length
 *   offset 30  fname fnl bytes
 *   offset 30+fnl+exl  data  csz bytes
 */
public class ZipParser {

    private byte[] data;

    public ZipParser(byte[] data) {
        this.data = data;
    }

    /**
     * Parse the ZIP and return a Map of filename -> byte[].
     */
    public Hashtable parse() throws Exception {
        Hashtable entries = new Hashtable();
        int pos = 0;
        while (pos + 4 <= data.length) {
            // Check for local file header signature
            if (readInt(pos) != 0x04034B50) {
                // Skip until we find one or reach end
                pos++;
                continue;
            }
            int method = readShort(pos + 8);
            int csz    = readInt(pos + 18);
            int usz    = readInt(pos + 22);
            int fnl    = readShort(pos + 26);
            int exl    = readShort(pos + 28);

            if (pos + 30 + fnl > data.length) break;
            String fname = new String(data, pos + 30, fnl, "UTF-8");

            int dataStart = pos + 30 + fnl + exl;
            if (dataStart + csz > data.length) break;

            byte[] content;
            if (method == 0) {
                // Stored
                content = new byte[csz];
                System.arraycopy(data, dataStart, content, 0, csz);
            } else if (method == 8) {
                // Deflated — use our pure-Java inflater
                content = inflate(data, dataStart, csz, usz);
            } else {
                // Unknown method — skip
                content = new byte[0];
            }

            if (!fname.endsWith("/")) { // skip directory entries
                entries.put(fname, content);
            }

            pos = dataStart + csz;
        }
        return entries;
    }

    // ── Tiny pure-Java DEFLATE inflater ───────────────────────────────────────
    // Implements enough of RFC 1951 for common .pkg files.
    // For very large or exotic deflate streams, falls back to raw copy.

    private byte[] inflate(byte[] src, int off, int csz, int usz) {
        try {
            return TinyInflater.inflate(src, off, csz, usz);
        } catch (Exception e) {
            // Fallback: return raw compressed bytes (user will see garbled output
            // but the installer won't crash)
            byte[] raw = new byte[csz];
            System.arraycopy(src, off, raw, 0, csz);
            return raw;
        }
    }

    // ── Little-endian readers ─────────────────────────────────────────────────

    private int readShort(int pos) {
        return (data[pos] & 0xFF) | ((data[pos + 1] & 0xFF) << 8);
    }

    private int readInt(int pos) {
        return (data[pos] & 0xFF)
             | ((data[pos + 1] & 0xFF) << 8)
             | ((data[pos + 2] & 0xFF) << 16)
             | ((data[pos + 3] & 0xFF) << 24);
    }
}


/**
 * TinyInflater
 * A minimal pure-Java DEFLATE decompressor (RFC 1951).
 * Handles non-compressed blocks (BTYPE=00),
 * fixed Huffman (BTYPE=01), and dynamic Huffman (BTYPE=10).
 * No external dependencies — runs on CLDC 1.0.
 */
class TinyInflater {

    // Fixed literal/length Huffman table (RFC 1951 section 3.2.6)
    private static final int[] FIXED_LL_BITS;
    private static final int[] FIXED_LL_CODES;
    // Fixed distance table
    private static final int[] FIXED_DIST_BITS;
    private static final int[] FIXED_DIST_CODES;

    static {
        // Build fixed literal/length table (288 symbols)
        FIXED_LL_BITS  = new int[288];
        FIXED_LL_CODES = new int[288];
        for (int i =   0; i <= 143; i++) FIXED_LL_BITS[i] = 8;
        for (int i = 144; i <= 255; i++) FIXED_LL_BITS[i] = 9;
        for (int i = 256; i <= 279; i++) FIXED_LL_BITS[i] = 7;
        for (int i = 280; i <= 287; i++) FIXED_LL_BITS[i] = 8;
        buildCodes(FIXED_LL_BITS, FIXED_LL_CODES);

        // Fixed distance table (32 symbols, all 5 bits)
        FIXED_DIST_BITS  = new int[32];
        FIXED_DIST_CODES = new int[32];
        for (int i = 0; i < 32; i++) FIXED_DIST_BITS[i] = 5;
        buildCodes(FIXED_DIST_BITS, FIXED_DIST_CODES);
    }

    private static void buildCodes(int[] lengths, int[] codes) {
        int maxLen = 0;
        for (int i = 0; i < lengths.length; i++)
            if (lengths[i] > maxLen) maxLen = lengths[i];

        int[] blCount = new int[maxLen + 1];
        for (int i = 0; i < lengths.length; i++) blCount[lengths[i]]++;

        int[] nextCode = new int[maxLen + 1];
        int code = 0;
        blCount[0] = 0;
        for (int bits = 1; bits <= maxLen; bits++) {
            code = (code + blCount[bits - 1]) << 1;
            nextCode[bits] = code;
        }
        for (int n = 0; n < lengths.length; n++) {
            int len = lengths[n];
            if (len != 0) {
                // DEFLATE sends Huffman codes MSB-first, but our bitBuf
                // fills LSB-first (each byte shifted left by bitCnt).
                // So peekBits(l) returns bits with first-received bit at LSB.
                // Store bit-reversed codes so direct comparison works.
                int c = nextCode[len];
                nextCode[len]++;
                int rev = 0;
                for (int b = 0; b < len; b++) { rev = (rev << 1) | (c & 1); c >>= 1; }
                codes[n] = rev;
            }
        }
    }

    // ── Length/distance extra-bits tables (RFC 1951) ──────────────────────────
    private static final int[] LENGTH_BASE  = {
        3,4,5,6,7,8,9,10,11,13,15,17,19,23,27,31,
        35,43,51,59,67,83,99,115,131,163,195,227,258
    };
    private static final int[] LENGTH_EXTRA = {
        0,0,0,0,0,0,0,0,1,1,1,1,2,2,2,2,
        3,3,3,3,4,4,4,4,5,5,5,5,0
    };
    private static final int[] DIST_BASE  = {
        1,2,3,4,5,7,9,13,17,25,33,49,65,97,129,193,
        257,385,513,769,1025,1537,2049,3073,4097,6145,
        8193,12289,16385,24577
    };
    private static final int[] DIST_EXTRA = {
        0,0,0,0,1,1,2,2,3,3,4,4,5,5,6,6,
        7,7,8,8,9,9,10,10,11,11,12,12,13,13
    };

    // ── Bit reader state ──────────────────────────────────────────────────────
    private byte[] src;
    private int    srcOff;
    private int    srcEnd;
    private int    bitBuf;
    private int    bitCnt;

    // ── Output ────────────────────────────────────────────────────────────────
    private byte[] out;
    private int    outPos;

    private TinyInflater(byte[] src, int off, int csz, int usz) {
        this.src    = src;
        this.srcOff = off;
        this.srcEnd = off + csz;
        this.out    = new byte[usz > 0 ? usz : 65536];
        this.outPos = 0;
    }

    public static byte[] inflate(byte[] src, int off, int csz, int usz)
            throws Exception {
        TinyInflater inf = new TinyInflater(src, off, csz, usz);
        inf.doInflate();
        if (usz > 0 && inf.outPos != usz) {
            // trim or extend
            byte[] r = new byte[inf.outPos];
            System.arraycopy(inf.out, 0, r, 0, inf.outPos);
            return r;
        }
        return inf.out;
    }

    private void doInflate() throws Exception {
        boolean bfinal;
        do {
            bfinal = readBits(1) == 1;
            int btype = readBits(2);
            if (btype == 0) {
                inflateStored();
            } else if (btype == 1) {
                inflateFixed();
            } else if (btype == 2) {
                inflateDynamic();
            } else {
                throw new Exception("Reserved BTYPE");
            }
        } while (!bfinal);
    }

    private void inflateStored() throws Exception {
        // Align to byte boundary
        bitBuf = 0; bitCnt = 0;
        int len  = (src[srcOff] & 0xFF) | ((src[srcOff + 1] & 0xFF) << 8);
        // int nlen = (src[srcOff+2]&0xFF)|((src[srcOff+3]&0xFF)<<8); // ~LEN
        srcOff += 4;
        ensureOut(outPos + len);
        System.arraycopy(src, srcOff, out, outPos, len);
        outPos += len;
        srcOff += len;
    }

    private void inflateFixed() throws Exception {
        inflateHuffman(FIXED_LL_BITS, FIXED_LL_CODES, 288,
                       FIXED_DIST_BITS, FIXED_DIST_CODES, 32);
    }

    private void inflateDynamic() throws Exception {
        int hlit  = readBits(5) + 257;
        int hdist = readBits(5) + 1;
        int hclen = readBits(4) + 4;

        int[] clOrder = {16,17,18,0,8,7,9,6,10,5,11,4,12,3,13,2,14,1,15};
        int[] clLens  = new int[19];
        for (int i = 0; i < hclen; i++) clLens[clOrder[i]] = readBits(3);

        int[] clCodes = new int[19];
        buildCodes(clLens, clCodes);

        int[] llLens   = readCodeLengths(clLens, clCodes, hlit);
        int[] distLens = readCodeLengths(clLens, clCodes, hdist);

        int[] llCodes   = new int[hlit];
        int[] distCodes = new int[hdist];
        buildCodes(llLens, llCodes);
        buildCodes(distLens, distCodes);

        inflateHuffman(llLens, llCodes, hlit, distLens, distCodes, hdist);
    }

    private int[] readCodeLengths(int[] clLens, int[] clCodes, int count)
            throws Exception {
        int[] lens = new int[count];
        int i = 0;
        while (i < count) {
            int sym = decodeSymbol(clLens, clCodes, 19);
            if (sym < 16) {
                lens[i++] = sym;
            } else if (sym == 16) {
                int rep = readBits(2) + 3;
                int prev = i > 0 ? lens[i - 1] : 0;
                for (int j = 0; j < rep; j++) lens[i++] = prev;
            } else if (sym == 17) {
                int rep = readBits(3) + 3;
                for (int j = 0; j < rep; j++) lens[i++] = 0;
            } else { // 18
                int rep = readBits(7) + 11;
                for (int j = 0; j < rep; j++) lens[i++] = 0;
            }
        }
        return lens;
    }

    private void inflateHuffman(int[] llLens, int[] llCodes, int llCount,
                                 int[] distLens, int[] distCodes, int distCount)
            throws Exception {
        while (true) {
            int sym = decodeSymbol(llLens, llCodes, llCount);
            if (sym == 256) break; // end of block
            if (sym < 256) {
                ensureOut(outPos + 1);
                out[outPos++] = (byte) sym;
            } else {
                // Back-reference
                int li = sym - 257;
                int len  = LENGTH_BASE[li]  + readBits(LENGTH_EXTRA[li]);
                int di   = decodeSymbol(distLens, distCodes, distCount);
                int dist = DIST_BASE[di]    + readBits(DIST_EXTRA[di]);
                ensureOut(outPos + len);
                int from = outPos - dist;
                for (int k = 0; k < len; k++) {
                    out[outPos++] = out[from++];
                }
            }
        }
    }

    // ── Huffman decoder — length-indexed canonical lookup ─────────────────────
    //
    // RFC 1951 Huffman codes are assigned in canonical order (MSB first) but
    // stored in the bit-stream LSB-first.  The naive "peek N bits, compare to
    // codes[sym]" approach in the original was wrong: it compared the LSB-first
    // peek value directly against the MSB-first canonical code without reversing,
    // so it only worked by accident on very small alphabets.
    //
    // Correct approach: for each bit-length L (1..maxLen) maintain:
    //   firstCode[L]  — smallest canonical code of length L
    //   firstSym[L]   — index into symTable[] of that first symbol
    //   symTable[]    — symbols sorted by (length, canonical order)
    //
    // To decode: read 1 bit at a time (accumulating into 'code'), and after
    // reading L bits check whether 'code' falls in the range for length L.
    // This is O(maxLen) per symbol (at most 15 iterations) and needs no
    // bit-reversal.
    //
    // We rebuild the lookup table every call from the lens[]/codes[] arrays
    // that buildCodes() already computed.  A small allocation per block but
    // negligible on feature-phone timescales.

    private int decodeSymbol(int[] lens, int[] codes, int count) throws Exception {
        // Find maximum code length
        int maxLen = 0;
        for (int i = 0; i < count; i++) if (lens[i] > maxLen) maxLen = lens[i];
        if (maxLen == 0) throw new Exception("Huffman: all lengths zero");

        // Count symbols per length
        int[] blCount = new int[maxLen + 1];
        for (int i = 0; i < count; i++) if (lens[i] > 0) blCount[lens[i]]++;

        // Build firstCode[L]: smallest code of each length (MSB-first canonical)
        int[] firstCode = new int[maxLen + 1];
        int code = 0;
        for (int l = 1; l <= maxLen; l++) {
            code = (code + (l > 1 ? blCount[l-1] : 0)) << 1;
            firstCode[l] = code;
            // recalculate properly:
        }
        // redo cleanly
        code = 0;
        blCount[0] = 0;
        int[] nextCode2 = new int[maxLen + 2];
        for (int l = 1; l <= maxLen; l++) {
            code = (code + blCount[l - 1]) << 1;
            nextCode2[l] = code;
        }

        // Build firstSym[L] and symTable (symbols in canonical order per length)
        int[] firstSym = new int[maxLen + 1];
        int[] symTable = new int[count];
        int[] pos      = new int[maxLen + 1];
        // count total symbols to place
        int total = 0;
        for (int l = 1; l <= maxLen; l++) { firstSym[l] = total; total += blCount[l]; }
        for (int i = 0; i < count; i++) {
            int l = lens[i];
            if (l > 0) { symTable[firstSym[l] + pos[l]] = i; pos[l]++; }
        }

        // Decode: accumulate bits one at a time, check range at each length
        int val = 0;
        int symIdx = 0;
        for (int l = 1; l <= maxLen; l++) {
            val = (val << 1) | readBits(1);
            // Number of symbols with this length
            int cnt = blCount[l];
            if (cnt > 0) {
                // firstCode[l] was computed by nextCode2
                int fc = nextCode2[l];
                if (val >= fc && val < fc + cnt) {
                    // val - fc = offset into the symbols of this length
                    return symTable[firstSym[l] + (val - fc)];
                }
                symIdx += cnt;
            }
        }
        throw new Exception("Huffman decode failure (val=" + val + ")");
    }

    // ── Bit I/O ───────────────────────────────────────────────────────────────

    private int readBits(int n) {
        while (bitCnt < n && srcOff < srcEnd) {
            bitBuf |= (src[srcOff++] & 0xFF) << bitCnt;
            bitCnt += 8;
        }
        int val = bitBuf & ((1 << n) - 1);
        bitBuf >>= n;
        bitCnt  -= n;
        return val;
    }

    private void ensureOut(int needed) {
        if (needed > out.length) {
            byte[] bigger = new byte[Math.max(needed, out.length * 2)];
            System.arraycopy(out, 0, bigger, 0, outPos);
            out = bigger;
        }
    }
}
