/** Reads a zip written without compression (as utils/zip.js writes it): { name: text }. For tests only. */
export async function unzipText(blob) {
  const bytes = new Uint8Array(await blob.arrayBuffer())
  const view = new DataView(bytes.buffer)
  const decoder = new TextDecoder()
  const files = {}
  let p = 0
  while (view.getUint32(p, true) === 0x04034b50) {
    const size = view.getUint32(p + 18, true)
    const nameLength = view.getUint16(p + 26, true)
    const name = decoder.decode(bytes.subarray(p + 30, p + 30 + nameLength))
    const start = p + 30 + nameLength
    files[name] = decoder.decode(bytes.subarray(start, start + size))
    p = start + size
  }
  return files
}
