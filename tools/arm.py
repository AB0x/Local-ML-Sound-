"""Runs the voice changer and the noise remover on a real ARM processor (same instruction families as Tensor G3)."""
import numpy as np, onnxruntime as ort, sys, urllib.request, os
B="https://huggingface.co/moonbox-dev/OpenVoiceV2-ONNX/resolve/main/int8/"
for f in ("ref_encoder","converter"): os.path.exists(f) or urllib.request.urlretrieve(B+f+".onnx", f)
print(ort.__version__, flush=True)
for th in (1,4,8):
    o=ort.SessionOptions(); o.intra_op_num_threads=th; r=ort.InferenceSession("ref_encoder",o); c=ort.InferenceSession("converter",o)
    for t in (4,20,86,400,900,1400):
        s=np.abs(np.random.randn(1,t,513)).astype(np.float32); e=r.run(None,{"spec":s})[0].reshape(1,256,1); y=c.run(None,{"spec":s.transpose(0,2,1).copy(),"noise":np.random.randn(1,192,t).astype(np.float32),"src_se":e,"tgt_se":e})[0]; print("ARM ok",th,t,y.shape,bool(np.isfinite(y).all()),flush=True)
