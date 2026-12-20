import json,base64,struct,urllib.request,urllib.error,random,string,sys,time

VID=sys.argv[1] if len(sys.argv)>1 else "dQw4w9WgXcQ"
CLIENT=sys.argv[2] if len(sys.argv)>2 else "ANDROID_VR"
CID=int(sys.argv[3]) if len(sys.argv)>3 else 28

UA_VR="com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1) gzip"
UA_MWEB="Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36,gzip(gfe)"

def ctx_for(c):
    if c=="ANDROID_VR":
        return {"client":{"clientName":"ANDROID_VR","clientVersion":"1.62.27","deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12","hl":"en","gl":"US","userAgent":UA_VR}},UA_VR,"28","1.62.27"
    return {"client":{"clientName":"MWEB","clientVersion":"2.20241202.07.00","hl":"en","gl":"US","userAgent":UA_MWEB}},UA_MWEB,"2","2.20241202.07.00"

ctx,UA,hname,hver=ctx_for(CLIENT)
body=json.dumps({"context":ctx,"videoId":VID,"contentCheckOk":True,"racyCheckOk":True}).encode()
req=urllib.request.Request("https://www.youtube.com/youtubei/v1/player?key=AIzaSyA8eiZmM1FaDVjRy-df2KTyQ_vz_yYM39w",
  data=body,headers={"Content-Type":"application/json","User-Agent":UA,"X-Youtube-Client-Name":hname,"X-Youtube-Client-Version":hver})
pr=json.load(urllib.request.urlopen(req,timeout=25))
st=pr.get("playabilityStatus",{})
sd=pr.get("streamingData") or {}
print("video",VID,"client",CLIENT,"status",st.get("status"),st.get("reason"))
sabr=sd.get("serverAbrStreamingUrl")
print("serverAbrStreamingUrl", "yes" if sabr else "NO", "pot_param", ("pot=" in (sabr or "")), "urls_with_url", sum(1 for f in (sd.get("adaptiveFormats") or []) if f.get("url")))
if not sabr: sys.exit("no sabr url")

mcc=pr.get("playerConfig",{}).get("mediaCommonConfig",{})
uc=(mcc.get("mediaUstreamerRequestConfig") or {}).get("videoPlaybackUstreamerConfig")
print("ustreamerConfig", "yes" if uc else "NO")
if not uc: sys.exit("no ustreamer config")
clientVersion=pr.get("responseContext",{}).get("serviceTrackingParams") and ctx["client"]["clientVersion"]
visitor=pr.get("responseContext",{}).get("visitorData")

af=sd.get("adaptiveFormats") or []
def pick_video():
    cands=[f for f in af if (f.get("mimeType","").startswith("video/mp4")) and f.get("height")]
    cands.sort(key=lambda f: (f.get("height") or 0))
    for f in cands:
        if (f.get("height") or 0)>=360: return f
    return cands[-1] if cands else None
def pick_audio():
    cands=[f for f in af if f.get("mimeType","").startswith("audio/mp4")]
    return cands[0] if cands else None
v=pick_video(); a=pick_audio()
print("chosen video itag",v and v.get("itag"),v and v.get("height"),"audio itag",a and a.get("itag"))

# ---- protobuf writer
def varint(n):
    out=b""
    n=int(n)
    while True:
        b=n&0x7f; n>>=7
        if n: out+=bytes([b|0x80])
        else: out+=bytes([b]); return out
def tag(f,w): return varint((f<<3)|w)
def f_varint(f,n): return tag(f,0)+varint(n)
def f_bytes(f,b): return tag(f,2)+varint(len(b))+b
def f_str(f,s): return f_bytes(f,s.encode())
def f_float(f,x): return tag(f,5)+struct.pack("<f",x)
def f_msg(f,b): return f_bytes(f,b)

def format_id(f):
    out=f_varint(1,f["itag"])
    lm=f.get("lastModified")
    if lm: out+=f_varint(2,int(lm))
    xt=f.get("xtags")
    if xt: out+=f_str(3,xt)
    return out

import os
FOLLOW=os.environ.get("FOLLOW","0")=="1"
PT=int(os.environ.get("PT","5000"))
def client_abr_state(v,a,track_mode):
    s=b""
    if FOLLOW and v:
        s+=f_varint(18,max(v.get("width") or 0,640))
        s+=f_varint(19,max(v.get("height") or 0,360))
    if v: s+=f_varint(21,max(v.get("height") or 0,360))
    if FOLLOW:
        bw=0
        for f in (a,v):
            if f and f.get("bitrate"): bw+=int(f["bitrate"])
        if bw: s+=f_varint(23,bw*2)
    s+=f_varint(34,1)
    s+=f_float(35,1.0)
    if track_mode: s+=f_varint(40,track_mode)
    s+=f_varint(28,PT if FOLLOW else 0)
    if a and a.get("audioTrackId"): s+=f_str(69,a["audioTrackId"])
    return s

def streamer_context(cid,client_version,pot=None):
    ci=f_varint(16,cid)+f_str(17,client_version)+f_str(21,"en-US")+f_str(22,"US")
    c=f_msg(1,ci)
    if pot: c+=f_bytes(2,pot)
    return c

cpn="".join(random.choice(string.ascii_uppercase+string.digits+"_-") for _ in range(16))
def b64d(x):
    x=x.replace('-','+').replace('_','/')
    x+='='*((4-len(x)%4)%4)
    return base64.b64decode(x)
bodyb=f_msg(1,client_abr_state(v,a,0))+f_bytes(5,b64d(uc))
if FOLLOW:
    if a: bodyb+=f_msg(2,format_id(a))
    if v: bodyb+=f_msg(2,format_id(v))
    bodyb+=f_varint(4,PT)
if a: bodyb+=f_msg(16,format_id(a))
if v: bodyb+=f_msg(17,format_id(v))
bodyb+=f_msg(19,streamer_context(CID,ctx["client"]["clientVersion"]))

url=sabr
if "alr=" not in url: url+=("&" if "?" in url else "?")+"alr=yes"
if "cpn=" not in url: url+="&cpn="+cpn
url+="&rn=%d"%(1 if FOLLOW else 0)
hdr={"Content-Type":"application/x-protobuf","Accept":"application/vnd.yt-ump","Accept-Encoding":"identity","User-Agent":UA}
if visitor: hdr["X-Goog-Visitor-Id"]=visitor
req2=urllib.request.Request(url,data=bodyb,headers=hdr,method="POST")
t0=time.time()
try:
    r=urllib.request.urlopen(req2,timeout=30)
    ct=r.headers.get("Content-Type",""); code=r.status
    raw=r.read()
except urllib.error.HTTPError as e:
    print("HTTP",e.code,e.headers.get("Content-Type"),e.read()[:300]); sys.exit(1)
print("http",code,"content-type",ct,"bytes",len(raw),"elapsed %.2fs"%(time.time()-t0))
if "yt-ump" not in ct.lower():
    print("body prefix",raw[:300]); sys.exit(1)

# ---- UMP parse
def read_ump(buf,i):
    f=buf[i]; i+=1
    if f<128: return f,i
    if f<192: return (f&0x3f)+64*buf[i],i+1
    if f<224: return (f&0x1f)+32*(buf[i]+256*buf[i+1]),i+2
    if f<240: return (f&0x0f)+16*(buf[i]+256*(buf[i+1]+256*buf[i+2])),i+3
    return buf[i]+256*(buf[i+1]+256*(buf[i+2]+256*buf[i+3])),i+4
i=0; hist={}; media_bytes=0; seg_end=0; headers=0; med_parts=0
while i<len(raw):
    t,i=read_ump(raw,i); sz,i=read_ump(raw,i)
    hist[t]=hist.get(t,0)+1
    if t==21:
        med_parts+=1; media_bytes+=sz
    if t==20: headers+=1
    if t==22: seg_end+=1
    i+=sz
print("ump parts",hist)
print("MEDIA parts",med_parts,"MEDIA_HEADER",headers,"MEDIA_END(segments)",seg_end,"media_bytes",media_bytes)
