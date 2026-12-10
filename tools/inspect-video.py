import av,sys
from pathlib import Path
from PIL import Image
video=av.open(sys.argv[1]); stream=video.streams.video[0]; output=Path(sys.argv[2]); output.mkdir(parents=True,exist_ok=True)
step=float(sys.argv[3]) if len(sys.argv)>3 else 2; next_t=0
print('duration',float(stream.duration*stream.time_base),flush=True)
for frame in video.decode(stream):
    t=float(frame.time or 0)
    if t >= next_t:
        img=frame.to_image(); img.thumbnail((540,960)); img.save(output/f'{int(next_t*10):05d}.jpg',quality=85)
        next_t+=step
print('frames',len(list(output.glob('*.jpg'))),flush=True)
