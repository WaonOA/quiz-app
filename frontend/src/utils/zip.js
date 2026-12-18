/** A zip archive stored without compression (Word and Excel files are such archives), and XML escaping. */

const TABLE = Array.from({ length: 256 }, (_, n) => {
  let c = n
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
  return c >>> 0
})

export function crc32(bytes) {
  let crc = 0xffffffff
  for (const b of bytes) crc = TABLE[(crc ^ b) & 0xff] ^ (crc >>> 8)
  return (crc ^ 0xffffffff) >>> 0
}

/** The archive as parts for a Blob; `files` are [name, text] pairs, in order. */
export function zip(files) {
  const encoder = new TextEncoder()
  const parts = []
  const central = []
  let offset = 0
  for (const [name, content] of files) {
    const nameBytes = encoder.encode(name)
    const data = encoder.encode(content)
    const crc = crc32(data)
    const header = (signature, extra) => {
      const head = new DataView(new ArrayBuffer(extra ? 46 : 30))
      let p = 0
      const u32 = (v) => (head.setUint32(p, v, true), (p += 4))
      const u16 = (v) => (head.setUint16(p, v, true), (p += 2))
      u32(signature)
      if (extra) u16(20) // made by
      u16(20) // needed to extract
      u16(0x0800) // names are UTF-8
      u16(0) // stored
      u16(0) // time
      u16(0x21) // date: 1980-01-01
      u32(crc)
      u32(data.length)
      u32(data.length)
      u16(nameBytes.length)
      u16(0)
      if (extra) {
        u16(0) // comment
        u16(0) // disk
        u16(0) // internal attributes
        u32(0) // external attributes
        u32(offset)
      }
      return new Uint8Array(head.buffer)
    }
    const local = header(0x04034b50, false)
    parts.push(local, nameBytes, data)
    central.push(header(0x02014b50, true), nameBytes)
    offset += local.length + nameBytes.length + data.length
  }
  const size = central.reduce((sum, b) => sum + b.length, 0)
  const end = new DataView(new ArrayBuffer(22))
  end.setUint32(0, 0x06054b50, true)
  end.setUint16(8, files.length, true)
  end.setUint16(10, files.length, true)
  end.setUint32(12, size, true)
  end.setUint32(16, offset, true)
  return [...parts, ...central, new Uint8Array(end.buffer)]
}

export const escapeXml = (text) =>
  String(text).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
