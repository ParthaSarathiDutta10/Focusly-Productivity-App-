from PIL import Image,ImageDraw
from pathlib import Path
import sys
folder=Path(sys.argv[1]); files=sorted(folder.glob('*.jpg')); width=200; cols=6; rows=4; h=390
for page in range(0,len(files),cols*rows):
    canvas=Image.new('RGB',(cols*width,rows*h),'#0d1016'); d=ImageDraw.Draw(canvas)
    for i,f in enumerate(files[page:page+cols*rows]):
        im=Image.open(f); im.thumbnail((width-8,h-26)); x=(i%cols)*width; y=(i//cols)*h
        canvas.paste(im,(x,y+24)); d.text((x+5,y+4),f'{int(f.stem)/10:g}s',fill='white')
    canvas.save(folder/f'sheet-{page//(cols*rows):02}.jpg',quality=90)
print(folder, 'frames',len(files),'sheets',(len(files)+cols*rows-1)//(cols*rows))
