import resvg_py, io, sys
from PIL import Image
from pathlib import Path
D=Path(__file__).parent
def png(n,s): return Image.open(io.BytesIO(bytes(resvg_py.svg_to_bytes(svg_string=(D/f"{n}.svg").read_text(encoding="utf-8"),width=s,height=s)))).convert("RGBA")
if __name__=="__main__":
    n=sys.argv[1:]; W=Image.new("RGB",(len(n)*400,520),"white")
    for i,k in enumerate(n):
        a=png(k,360); W.paste(a,(i*400+20,20),a); b=png(k,84); W.paste(b,(i*400+158,410),b)
    W.save(D/"sheet.png")
