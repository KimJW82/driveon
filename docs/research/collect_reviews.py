import json,sys,time,os
from google_play_scraper import reviews,Sort,app
sys.stdout.reconfigure(encoding="utf-8")
D=os.path.join(os.path.dirname(os.path.abspath(__file__)),"reviews")
A=["soo.project.navimode_olleh","com.cubesugar2014.lexi_pro","net.softm.startnavi.poweron","com.jhj.autonaviclose","com.autonavi.app","com.eraevidence.auto.launcher","com.mayonedev.locate","com.jhj.automusicstart","net.softm.startbluetooth.music","net.softm.startnavi.shortcut"]
for p in A:
    out=[];tok=None
    while True:
        try: r,tok=reviews(p,lang="ko",country="kr",sort=Sort.NEWEST,count=200,continuation_token=tok)
        except Exception as e: print(p,"ERR",e); break
        out+=r
        if not r or tok is None or tok.token is None: break
        time.sleep(1)
    o=[{"s":x["score"],"at":str(x["at"])[:10],"v":x.get("reviewCreatedVersion"),"up":x["thumbsUpCount"],"t":x["content"],"re":x.get("replyContent"),"reAt":str(x.get("repliedAt"))[:10] if x.get("repliedAt") else None} for x in out]
    json.dump(o,open(os.path.join(D,p+".json"),"w",encoding="utf-8"),ensure_ascii=False,indent=1)
    c=[sum(x["s"]==k for x in o) for k in range(1,6)]; rec=[x for x in o if x["at"]>="2026-01-01"]
    print(p,len(o),"1-5★",c,"2026~:",len(rec),"avg",round(sum(x["s"] for x in rec)/len(rec),2) if rec else "-","답변율",round(sum(bool(x["re"]) for x in o)/max(1,len(o)),2), o[-1]["at"] if o else "", o[0]["at"] if o else "")
