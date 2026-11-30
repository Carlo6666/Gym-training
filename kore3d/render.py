"""Render della scena KORE.

Esempi:
  anteprima:  python render.py --blend output/KORE_lat_machine.blend --frames 1,91,181,271 --pct 50 --samples 24 --out output/anteprime
  completo:   python render.py --blend output/KORE_lat_machine.blend --all --out output/fotogrammi --mp4 output/KORE_lat_machine_60fps.mp4
  a blocchi:  --start 1 --end 120  (riprende saltando i fotogrammi gia' presenti)
"""
import argparse
import os
import subprocess
import sys
import time

import bpy


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--blend', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--frames', default='')
    ap.add_argument('--all', action='store_true')
    ap.add_argument('--start', type=int, default=None)
    ap.add_argument('--end', type=int, default=None)
    ap.add_argument('--pct', type=int, default=100)
    ap.add_argument('--samples', type=int, default=None)
    ap.add_argument('--camera', default=None)
    ap.add_argument('--engine', default=None)
    ap.add_argument('--mp4', default=None)
    args = ap.parse_args([a for a in sys.argv[1:] if a != '--'])
    bpy.ops.wm.open_mainfile(filepath=args.blend)
    sc = bpy.context.scene
    sc.render.resolution_percentage = args.pct
    if args.engine:
        sc.render.engine = args.engine
    if args.samples and sc.render.engine == 'CYCLES':
        sc.cycles.samples = args.samples
    if args.camera:
        sc.camera = bpy.data.objects[args.camera]
    os.makedirs(args.out, exist_ok=True)
    if args.frames:
        frames = [int(x) for x in args.frames.split(',')]
    else:
        a = args.start or sc.frame_start
        b = args.end or sc.frame_end
        frames = list(range(a, b + 1))
    for f in frames:
        path = os.path.join(args.out, f'f{f:04d}.png')
        if os.path.exists(path) and os.path.getsize(path) > 0:
            continue
        t = time.time()
        sc.frame_set(f)
        sc.render.filepath = path
        bpy.ops.render.render(write_still=True)
        print(f'FRAME {f} {time.time() - t:.1f}s', flush=True)
    if args.mp4:
        fps = sc.render.fps
        subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-framerate', str(fps),
                               '-i', os.path.join(args.out, 'f%04d.png'), '-c:v', 'libx264', '-preset', 'slow',
                               '-crf', '16', '-pix_fmt', 'yuv420p', '-r', str(fps), '-movflags', '+faststart', args.mp4])
        print('MP4', args.mp4)


if __name__ == '__main__':
    main()
