// SVGO로 정리 → resvg로 PNG. 사용: node render.mjs <폴더> <글꼴파일...>
import { Resvg } from '@resvg/resvg-js'
import { optimize } from 'svgo'
import fs from 'node:fs'
import path from 'node:path'

const [dir, ...fonts] = process.argv.slice(2)
for (const f of fs.readdirSync(dir).filter(f => f.endsWith('.svg') && !f.endsWith('.min.svg'))) {
  const src = fs.readFileSync(path.join(dir, f), 'utf8')
  const min = optimize(src, { multipass: true }).data
  fs.writeFileSync(path.join(dir, f.replace('.svg', '.min.svg')), min)
  const r = new Resvg(min, {
    font: { fontFiles: fonts, loadSystemFonts: false, defaultFontFamily: 'Pretendard' },
    shapeRendering: 2, textRendering: 2,
  })
  const png = r.render().asPng()
  fs.writeFileSync(path.join(dir, f.replace('.svg', '.png')), png)
  console.log(f, `svg ${src.length}→${min.length}B`, `png ${png.length}B`)
}
