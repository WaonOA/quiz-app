import qrcode from 'qrcode-generator'
import { useMemo } from 'react'

/** White margin around the code; scanners need at least 4 modules. */
const QUIET = 4

/** A QR code as one SVG path. Always dark on white, also in the dark theme: not every camera reads it inverted. */
export function QrCode({ value, label }) {
  const { size, path } = useMemo(() => {
    const qr = qrcode(0, 'M')
    qr.addData(value)
    qr.make()
    const count = qr.getModuleCount()
    let d = ''
    for (let y = 0; y < count; y++) {
      for (let x = 0; x < count; x++) if (qr.isDark(y, x)) d += `M${x + QUIET} ${y + QUIET}h1v1h-1z`
    }
    return { size: count + 2 * QUIET, path: d }
  }, [value])
  return (
    <svg className="qr-code" viewBox={`0 0 ${size} ${size}`} role="img" aria-label={label} shapeRendering="crispEdges">
      <rect width={size} height={size} fill="#fff" />
      <path d={path} fill="#000" />
    </svg>
  )
}
