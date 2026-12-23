#!/usr/bin/env python3
"""Runs every candidate model for real (Arabic + English) and prints a table.
STT is scored on human recordings (Google FLEURS); TTS and cloning are scored by
transcribing the generated speech. Times are for a 4-core GitHub server, so only
the *relative* speed matters for a phone."""
import csv, glob, os, re, subprocess, sys, tarfile, time, traceback, urllib.request, zipfile
import numpy as np, soundfile as sf, sherpa_onnx as so, soxr
from piper_phonemize import phonemize_espeak
GH = "https://github.com/k2-fsa/sherpa-onnx/releases/download"
T = 4
def sh(c): subprocess.run(c, shell=True, check=True)
def bundle(kind, name):
    if not os.path.isdir(name): sh(f"curl -sSL --retry 3 {GH}/{kind}-models/{name}.tar.bz2 | tar xj")
    print("FILES", name, [(os.path.relpath(f, name), os.path.getsize(f)) for f in sorted(glob.glob(name+"/**", recursive=True)) if os.path.isfile(f) and "espeak-ng-data" not in f and "test_wavs" not in f and "dict/" not in f])
    return name
def get(url, out):
    if not os.path.exists(out): sh(f"curl -sSL --retry 3 -o {out} '{url}'")
    return out
def norm(t, ar):
    t = re.sub(r"[\u064b-\u0652\u0670\u0640]", "", t.lower())
    if ar: t = re.sub("[إأآٱ]", "ا", t).replace("ى", "ي").replace("ة", "ه").replace("ؤ","و").replace("ئ","ي")
    t = re.sub(r"[^\w\s]", " ", t); return t.split()
def err(ref, hyp, ar):
    r, h = norm(ref, ar), norm(hyp, ar); d = list(range(len(h)+1))
    for i, a in enumerate(r, 1):
        p, d[0] = d[0], i
        for j, b in enumerate(h, 1): p, d[j] = d[j], min(d[j]+1, d[j-1]+1, p+(a != b))
    return d[-1], len(r)
def fleurs(lang, n=20):
    b = f"https://huggingface.co/datasets/google/fleurs/resolve/main/data/{lang}"
    get(f"{b}/dev.tsv", f"{lang}.tsv"); get(f"{b}/audio/dev.tar.gz", f"{lang}.tgz")
    if not os.path.isdir(lang): os.mkdir(lang); sh(f"tar xzf {lang}.tgz -C {lang}")
    rows, seen = [], set()
    for r in csv.reader(open(f"{lang}.tsv", encoding="utf8"), delimiter="\t", quoting=csv.QUOTE_NONE):
        if r[0] in seen: continue
        seen.add(r[0]); w, sr = sf.read(f"{lang}/dev/{r[1]}", dtype="float32"); rows.append((w, sr, r[2]))
        if len(rows) == n: break
    return rows
def off(rec, w, sr, lang=None):
    s = rec.create_stream()
    if lang: s.set_option("language", lang)
    s.accept_waveform(sr, w); rec.decode_stream(s); return s.result.text
def onl(rec, w, sr, lang=None):
    s = rec.create_stream()
    if lang: s.set_option("language", lang)
    s.accept_waveform(sr, w); s.accept_waveform(sr, np.zeros(sr*2, np.float32)); s.input_finished()
    while rec.is_ready(s): rec.decode_stream(s)
    return rec.get_result(s)
def f1(d, *pats):
    for p in pats:
        g = sorted(glob.glob(f"{d}/{p}"))
        if g: return g[0]
    raise FileNotFoundError((d, pats))
def whisper(n, lang):
    d = bundle("asr", f"sherpa-onnx-whisper-{n}")
    return so.OfflineRecognizer.from_whisper(f1(d,"*encoder.int8.onnx"), f1(d,"*decoder.int8.onnx"), f1(d,"*tokens.txt"), language=lang, num_threads=T)
def trans(d, **k):
    return so.OnlineRecognizer.from_transducer(tokens=f"{d}/tokens.txt", encoder=f1(d,"encoder*int8.onnx","encoder*.onnx"), decoder=f1(d,"decoder*int8.onnx","decoder*.onnx"), joiner=f1(d,"joiner*int8.onnx","joiner*.onnx"), num_threads=T, **k)
def stt():
    A = "sherpa-onnx-"
    data = {"ar": fleurs("ar_eg"), "en": fleurs("en_us")}
    def moon(n): d = bundle("asr", A+n); return so.OfflineRecognizer.from_moonshine_v2(f1(d,"encoder*"), f1(d,"decoder*"), f"{d}/tokens.txt", num_threads=T)
    def omni(l): d = bundle("asr", A+"omnilingual-asr-1600-languages-300M-ctc-v2-int8-2026-02-05"); return so.OfflineRecognizer.from_omnilingual_asr_ctc(f1(d,"model*.onnx"), f"{d}/tokens.txt", num_threads=T)
    def coh(l): d = bundle("asr", A+"cohere-transcribe-2.0-nano-int8"); return so.OfflineRecognizer.from_cohere_transcribe(f1(d,"*encoder*onnx"), f1(d,"*decoder*onnx"), f"{d}/tokens.txt", num_threads=T)
    def qwen(l): d = bundle("asr", A+"qwen3-asr-0.6B-int8-2026-03-25"); return so.OfflineRecognizer.from_qwen3_asr(f1(d,"conv*onnx"), f1(d,"encoder*onnx"), f1(d,"decoder*onnx"), f1(d,"tokenizer"), num_threads=T)
    def para(n): d = bundle("asr", A+n); return so.OfflineRecognizer.from_transducer(f1(d,"encoder*onnx"), f1(d,"decoder*onnx"), f1(d,"joiner*onnx"), f"{d}/tokens.txt", num_threads=T, model_type="nemo_transducer")
    W = [(f"whisper-{n}", l, (lambda n=n,l=l: whisper(n,l)), off, None) for n in ("tiny","base","small","turbo") for l in ("ar","en")]
    W += [("moonshine-base-ar","ar",lambda: moon("moonshine-base-ar-quantized-2026-02-27"),off,None),
      ("moonshine-tiny-en","en",lambda: moon("moonshine-tiny-en-quantized-2026-02-27"),off,None),
      ("moonshine-base-en","en",lambda: moon("moonshine-base-en-quantized-2026-02-27"),off,None),
      ("parakeet-redux","en",lambda: para("nemo-parakeet-tdt-0.6b-redux-int8"),off,None),
      ("parakeet-ultra","en",lambda: para("nemo-parakeet-tdt-0.6b-ultra-int8"),off,None),
      ("kroko-stream-en","en",lambda: trans(bundle("asr",A+"streaming-zipformer-en-kroko-2025-08-06")),onl,None),
      ("zipformer-stream-multi","ar",lambda: trans(bundle("asr",A+"streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10")),onl,None),
      ("zipformer-stream-multi","en",lambda: trans(bundle("asr",A+"streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10")),onl,None)]
    for l in ("ar","en"):
        W += [("omnilingual-300m",l,lambda l=l: omni(l),off,None),("cohere-nano",l,lambda l=l: coh(l),off,l),("cohere-nano-auto",l,lambda l=l: coh(l),off,"auto"),("qwen3-asr",l,lambda l=l: qwen(l),off,None),
          ("nemotron-560",l,lambda l=l: trans(bundle("asr",A+"nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11")),onl,{"ar":"ar-AR","en":"en-US"}[l]),
          ("nemotron-560-auto",l,lambda l=l: trans(bundle("asr",A+"nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11")),onl,"auto")]
    only=os.environ.get('ONLY','').split()
    for name, l, mk, run, opt in W:
        if only and not any(o in name for o in only): continue
        try:
            t0=time.time(); r = mk(); load=time.time()-t0; e=n=0; t0=time.time(); dur=0; ex=""
            for w, sr, ref in data[l]:
                h = run(r, w, sr, opt); a,b = err(ref,h,l=="ar"); e+=a; n+=b; dur+=len(w)/sr; ex = ex or h
            print(f"STT|{name}|{l}|WER {100*e/n:.1f}%|RTF {(time.time()-t0)/dur:.3f}|{ex[:110]}", flush=True); del r
        except Exception as x: print(f"STT|{name}|{l}|FAIL|{x!r}"[:400], flush=True)
AR = ["مرحبا بكم في معمل الصوت المحلي، هذا التطبيق يعمل بالكامل على الهاتف بدون إنترنت.", "تتحول الموجات الصوتية إلى أرقام، ثم يتعلم النموذج العلاقة بين الحروف والأصوات.", "أحب شرب القهوة في الصباح قبل الذهاب إلى العمل."]
EN = ["Welcome to the local sound lab. This app runs entirely on your phone without the internet.", "Sound waves become numbers, and the model learns how letters relate to sounds.", "I like to drink coffee in the morning before going to work."]
class CV:
    def __init__(s, p="fp16"):
        import onnxruntime as ort
        os.makedirs("ov", exist_ok=True); b=f"https://huggingface.co/moonbox-dev/OpenVoiceV2-ONNX/resolve/main/{p}/"
        s.r=ort.InferenceSession(get(b+"ref_encoder.onnx",f"ov/r{p}.onnx")); s.c=ort.InferenceSession(get(b+"converter.onnx",f"ov/c{p}.onnx"))
        for x in (s.r,s.c): print("OV", p, [(i.name,i.shape,i.type) for i in x.get_inputs()], [(o.name,o.shape) for o in x.get_outputs()])
    def spec(s,w):
        x=np.pad(w,384,mode="reflect"); win=.5-.5*np.cos(2*np.pi*np.arange(1024)/1024); n=1+(len(x)-1024)//256
        S=np.fft.rfft(x[np.arange(1024)[None]+256*np.arange(n)[:,None]]*win,axis=1); return np.sqrt(np.abs(S)**2+1e-6).T[None].astype(np.float32)
    def se(s,w): return s.r.run(None,{"spec":s.spec(w).transpose(0,2,1).copy()})[0][...,None]
    def go(s,w,sr,ref,rsr):
        a=soxr.resample(w,sr,22050).astype(np.float32); b=soxr.resample(ref,rsr,22050).astype(np.float32); sp=s.spec(a)
        return s.c.run(None,{"spec":sp,"noise":np.random.default_rng(0).standard_normal((1,192,sp.shape[2])).astype(np.float32),"src_se":s.se(a),"tgt_se":s.se(b)})[0][0,0],22050
def cfg(**k):
    c=so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(num_threads=T,**k)); assert c.validate(); return so.OfflineTts(c)
def tts():
    judge={l: whisper("turbo", l) for l in ("ar","en")}
    get("https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx","spk.onnx")
    spk=so.SpeakerEmbeddingExtractor(so.SpeakerEmbeddingExtractorConfig(model="spk.onnx"))
    def emb(w,sr):
        s=spk.create_stream(); s.accept_waveform(sr,w); s.input_finished(); v=np.array(spk.compute(s)); return v/np.linalg.norm(v)
    if not os.path.isdir("catt"): get("https://github.com/abjadai/catt/releases/download/v2/eo_model_onnx.zip","catt.zip"); zipfile.ZipFile("catt.zip").extractall("catt")
    print("FILES catt",[(f,os.path.getsize(f)) for f in glob.glob("catt/**",recursive=True) if os.path.isfile(f)])
    enc,dec=[glob.glob(f"catt/**/{x}.onnx",recursive=True)[0] for x in ("encoder","decoder")]
    dia=so.OfflineDiacritization(so.OfflineDiacritizationConfig(model=so.OfflineDiacritizationModelConfig(catt_encoder=enc,catt_decoder=dec)))
    t0=time.time(); ARD=[dia.add_diacritics(x) for x in AR]; print("CATT", time.time()-t0, ARD)
    def piper(n):
        d=bundle("tts",n); return cfg(vits=so.OfflineTtsVitsModelConfig(model=f1(d,"*.onnx"),tokens=f"{d}/tokens.txt"))
    def kok(n):
        d=bundle("tts",n); return cfg(kokoro=so.OfflineTtsKokoroModelConfig(model=f1(d,"model*.onnx"),voices=f"{d}/voices.bin",tokens=f"{d}/tokens.txt"))
    def kit(n):
        d=bundle("tts",n); return cfg(kitten=so.OfflineTtsKittenModelConfig(model=f1(d,"model*.onnx"),voices=f"{d}/voices.bin",tokens=f"{d}/tokens.txt"))
    def sup():
        d=bundle("tts","sherpa-onnx-supertonic-3-tts-int8-2026-05-11"); return cfg(supertonic=so.OfflineTtsSupertonicModelConfig(duration_predictor=f1(d,"duration*onnx"),text_encoder=f1(d,"text_enc*onnx"),vector_estimator=f1(d,"vector*onnx"),vocoder=f1(d,"vocoder*onnx"),tts_json=f1(d,"tts.json"),unicode_indexer=f1(d,"unicode*"),voice_style=f1(d,"voice*")))
    def pocket():
        d=bundle("tts","sherpa-onnx-pocket-tts-int8-2026-01-26"); return cfg(pocket=so.OfflineTtsPocketModelConfig(lm_flow=f1(d,"lm_flow*"),lm_main=f1(d,"lm_main*"),encoder=f1(d,"encoder*"),decoder=f1(d,"decoder*"),text_conditioner=f1(d,"text_cond*"),vocab_json=f1(d,"vocab*"),token_scores_json=f1(d,"token_scores*")))
    def zipv():
        d=bundle("tts","sherpa-onnx-zipvoice-distill-int8-zh-en-emilia"); get(f"{GH}/vocoder-models/vocos_24khz.onnx","vocos_24khz.onnx"); get(f"{GH}/tts-models/lexicon-en-us.txt","lexicon-en-us.txt")
        print("VOCOS",os.path.getsize("vocos_24khz.onnx"))
        return cfg(zipvoice=so.OfflineTtsZipvoiceModelConfig(tokens=f"{d}/tokens.txt",encoder=f1(d,"encoder*"),decoder=f1(d,"decoder*"),lexicon=f"{d}/lexicon.txt,lexicon-en-us.txt",vocoder="vocos_24khz.onnx"))
    refs={"ar":fleurs("ar_eg")[1],"en":fleurs("en_us")[1]}
    M=[(n,"ar",lambda n=n: piper(n),"ar",d) for n in ("vits-piper-ar_JO-kareem-low","vits-piper-ar_JO-kareem-medium","vits-piper-ar_JO-kareem-medium-int8","vits-piper-ar_JO-SA_miro_V2-high","vits-piper-ar_JO-SA_dii-high") for d in (0,1)]
    M+=[("nabra-82m-arabic-int8","ar",lambda: kok("nabra-82m-arabic-int8"),"ar",d) for d in (0,1)]
    M+=[("supertonic3","ar",sup,None,d) for d in (0,1)]+[("supertonic3","en",sup,None,0)]
    M+=[(n,"en",lambda n=n: piper(n),"en-us",0) for n in ("vits-piper-en_US-lessac-medium","vits-piper-en_US-lessac-medium-int8","vits-piper-en_US-ryan-high")]
    M+=[(n,"en",lambda n=n: kok(n),"en-us",0) for n in ("kokoro-int8-en-v0_19","kokoro-int8-multi-lang-v1_0")]
    M+=[(n,"en",lambda n=n: kit(n),"en-us",0) for n in ("kitten-nano-en-v0_8-int8","kitten-mini-en-v0_8")]
    M+=[("pocket","en",pocket,"REF",0),("zipvoice","en",zipv,"REF",0)]
    cv={p:CV(p) for p in ("fp16","int8")}; os.makedirs("out",exist_ok=True)
    for name,l,mk,ph,d in M:
        try:
            t0=time.time(); t=mk(); load=time.time()-t0; e=n=0; dur=tt=0; ex=""; wav=[]
            for x in (ARD if d else AR) if l=="ar" else EN:
                g=so.GenerationConfig(); g.sid=0
                if name=="supertonic3": g.num_steps=8; g.extra["lang"]=l
                if ph=="REF":
                    w,sr,rt=refs["en"]; g.reference_audio=w[:sr*10]; g.reference_sample_rate=sr
                    if name=="zipvoice": g.reference_text=rt; g.num_steps=4
                    if name=="zipvoice": g.reference_audio=w
                elif ph: g.phoneme_codepoints=[[ord(c) for c in s] for s in phonemize_espeak(x,ph)]
                t0=time.time(); a=t.generate("" if ph and ph!="REF" else x,g); tt+=time.time()-t0
                w=np.array(a.samples,np.float32); dur+=len(w)/a.sample_rate; wav.append(w); h=off(judge[l],soxr.resample(w,a.sample_rate,16000),16000); p,q=err(x,h,l=="ar"); e+=p; n+=q; ex=ex or h
            w=np.concatenate(wav); sim="" 
            if ph=="REF": sim=f"SIM {float(emb(w,a.sample_rate)@emb(refs['en'][0],refs['en'][1])):.2f}"
            print(f"TTS|{name}|{l}|tashkeel={d}|WER {100*e/n:.0f}%|RTF {tt/dur:.3f}|{a.sample_rate}Hz spk={t.num_speakers}|load {load:.1f}|{sim}|{ex[:110]}",flush=True)
            if name in ("supertonic3","vits-piper-ar_JO-kareem-medium","nabra-82m-arabic-int8","kokoro-int8-multi-lang-v1_0"):
                for p,c in cv.items():
                  for rl,(rw,rsr,_) in refs.items():
                    e=n=0; tt=0; o=[]
                    for x,w1 in zip(AR if l=="ar" else EN,wav):
                        t0=time.time(); y,ysr=c.go(w1,a.sample_rate,rw,rsr); tt+=time.time()-t0; o.append(y); h=off(judge[l],soxr.resample(y,ysr,16000),16000); q,r=err(x,h,l=="ar"); e+=q;n+=r
                    y=np.concatenate(o); R=emb(rw,rsr)
                    print(f"CLONE|{name}+openvoice-{p}|{l}|tashkeel={d}|ref={rl}|WER {100*e/n:.0f}%|RTF {tt/(len(y)/ysr):.3f}|SIM before {float(emb(w,a.sample_rate)@R):.2f} after {float(emb(y,ysr)@R):.2f}",flush=True)
            del t
        except Exception as x: print(f"TTS|{name}|{l}|FAIL|{x!r}"[:500],flush=True); traceback.print_exc()
def pocket():
    j=whisper("turbo","en"); d=bundle("tts","sherpa-onnx-pocket-tts-int8-2026-01-26")
    t=cfg(pocket=so.OfflineTtsPocketModelConfig(lm_flow=f1(d,"lm_flow*"),lm_main=f1(d,"lm_main*"),encoder=f1(d,"encoder*"),decoder=f1(d,"decoder*"),text_conditioner=f1(d,"text_cond*"),vocab_json=f1(d,"vocab*"),token_scores_json=f1(d,"token_scores*")))
    get("https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx","spk.onnx")
    spk=so.SpeakerEmbeddingExtractor(so.SpeakerEmbeddingExtractorConfig(model="spk.onnx"))
    def emb(w,sr): s=spk.create_stream(); s.accept_waveform(sr,w); s.input_finished(); v=np.array(spk.compute(s)); return v/np.linalg.norm(v)
    R=[("fleurs%d"%i,)+fleurs("en_us")[i][:2] for i in (0,1,4,7)]+[(os.path.basename(f),)+sf.read(f,dtype="float32") for f in glob.glob(d+"/test_wavs/*.wav")[:3]]
    for n,w,sr in R:
        if w.ndim>1: w=w[:,0]
        for lv in ("raw","norm"):
            x=w if lv=="raw" else w/np.abs(w).max()*.7
            for seed in ("1","7"):
                e=m=0; o=[]; hy=[]
                for tx in EN:
                    g=so.GenerationConfig(); g.reference_audio=x; g.reference_sample_rate=sr; g.extra["seed"]=seed; a=t.generate(tx,g); y=np.array(a.samples,np.float32); o.append(y); h=off(j,soxr.resample(y,24000,16000),16000); p,q=err(tx,h,False); e+=p;m+=q; hy.append(h[:40])
                print(f"POCKET|{n}|peak {np.abs(w).max():.2f}|{lv}|seed {seed}|WER {100*e/m:.0f}%|SIM {float(emb(np.concatenate(o),24000)@emb(w,sr)):.2f}|{hy}",flush=True)
{"stt":stt,"tts":tts,"pocket":pocket,"sttx":lambda:(os.environ.update(ONLY="cohere kroko"),stt())}[sys.argv[1]]()
