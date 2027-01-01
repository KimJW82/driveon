# DriveSwitch 경쟁 앱 찾기 + 리뷰 전수 수집 (Play)
import json,sys,time,os
from google_play_scraper import search,app,reviews,Sort
sys.stdout.reconfigure(encoding="utf-8")
D=os.path.join(os.path.dirname(os.path.abspath(__file__)),"reviews")
Q=["네비 자동실행","내비 자동실행","티맵 자동실행","네비게이션 자동 실행 종료","카카오내비 자동실행","블루투스 연결 앱 자동실행","충전 앱 자동실행","차량 블루투스 자동실행","네이버지도 자동실행","자동차 앱 자동 실행","오토내비","차량용 런처","블루투스 음악 자동재생","car bluetooth auto launch","네비 자동종료","앱 자동실행"]
found={}
for q in Q:
    try: hits=search(q,lang="ko",country="kr",n_hits=20)
    except Exception as e: print("ERR",q,e); hits=[]
    for r,x in enumerate(hits):
        if x.get("appId"): found.setdefault(x["appId"],{"title":x["title"],"q":[]})["q"].append(f"{q}#{r+1}")
    time.sleep(1.3)
for extra in ("com.jhj.autonaviclose","soo.project.navimode_olleh","com.autonavi.app"): found.setdefault(extra,{"title":"?","q":["memo"]})
for k,v in found.items():
    try:
        a=app(k,lang="ko",country="kr"); v.update({f:a.get(f) for f in("title","developer","realInstalls","score","ratings","reviews","histogram","lastUpdatedOn","free","price","adSupported","offersIAP","inAppProductPrice","summary","description","genre")})
    except Exception as e: v["err"]=str(e)[:80]
    time.sleep(0.5)
json.dump(found,open(os.path.join(D,"_landscape.json"),"w",encoding="utf-8"),ensure_ascii=False,indent=1)
for k,v in sorted(found.items(),key=lambda t:-(t[1].get("realInstalls") or 0)): print(k,"|",v["title"],"|",v.get("developer"),"|",v.get("realInstalls"),"|",v.get("score") and round(v["score"],2),v.get("reviews"),"|",v.get("lastUpdatedOn"),"|",v.get("inAppProductPrice"),"|",len(v["q"]))
