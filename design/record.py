"""스플래시 시안 A/B/C 모션을 영상으로 녹화 (Edge 사용)"""
import pathlib, shutil, time
from playwright.sync_api import sync_playwright

HERE = pathlib.Path(__file__).resolve().parent
URL = (HERE / "logo-splash-v1.html").as_uri()
OUT = HERE / "_rec"
shutil.rmtree(OUT, ignore_errors=True)

with sync_playwright() as p:
    b = p.chromium.launch(channel="msedge")
    ctx = b.new_context(viewport={"width": 1560, "height": 780}, device_scale_factor=1,
                        record_video_dir=str(OUT), record_video_size={"width": 1560, "height": 780})
    pg = ctx.new_page()
    pg.goto(URL)
    pg.wait_for_load_state("networkidle")
    # 휴대폰 3대가 화면에 오도록 스크롤
    pg.evaluate("window.scrollTo(0, document.querySelector('.phone').getBoundingClientRect().top + scrollY - 10)")
    time.sleep(0.6)
    for _ in range(3):
        pg.evaluate("document.querySelectorAll('.replay').forEach(b => b.click())")
        time.sleep(2.4)
    ctx.close(); b.close()
vid = next(OUT.glob("*.webm"))
shutil.move(str(vid), str(HERE / "splash-motion.webm"))
shutil.rmtree(OUT, ignore_errors=True)
print("ok")
