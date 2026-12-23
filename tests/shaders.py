"""Check the actual camera shaders using the Android SDK emulator's EGL libraries on Windows."""
import ctypes as c
import os, re, pathlib, sys
gpu=pathlib.Path(os.environ['ANDROID_HOME'])/'emulator'/'lib64'/('gles_'+(sys.argv[1] if len(sys.argv)>1 else 'angle'))
with os.add_dll_directory(str(gpu)):
    gl=c.WinDLL(str(gpu/'libGLESv2.dll'))
    egl=c.WinDLL(str(gpu/'libEGL.dll'))
def fn(lib,name,result,*args):
    f=getattr(lib,name)
    f.restype=result
    f.argtypes=args
    return f
p,i,u=c.c_void_p,c.c_int,c.c_uint
def attrs(*a):return (i*(len(a)+1))(*a,0x3038)
d=fn(egl,'eglGetDisplay',p,p)(None)
assert fn(egl,'eglInitialize',u,p,p,p)(d,None,None)
cfg=p()
n=i()
assert fn(egl,'eglChooseConfig',u,p,p,p,i,p)(d,attrs(0x3033,1,0x3040,0x40),c.byref(cfg),1,c.byref(n)) and n.value
ctx=fn(egl,'eglCreateContext',p,p,p,p,p)(d,cfg,None,attrs(0x3098,3))
surf=fn(egl,'eglCreatePbufferSurface',p,p,p,p)(d,cfg,attrs(0x3057,8,0x3056,8))
assert fn(egl,'eglMakeCurrent',u,p,p,p,p)(d,surf,surf,ctx)
print(fn(gl,'glGetString',c.c_char_p,u)(0x1f02))
print([e for e in fn(gl,'glGetString',c.c_char_p,u)(0x1f03).split() if b'external' in e])
source=pathlib.Path('app/src/main/java/studio/nexttake/Pipeline.java').read_text(encoding='utf-8')
program=fn(gl,'glCreateProgram',u)()
def verify(obj,kind,flag):
    ok=i()
    fn(gl,'glGet'+kind+'iv',None,u,u,p)(obj,flag,c.byref(ok))
    if not ok.value:
        log=c.create_string_buffer(4096)
        fn(gl,'glGet'+kind+'InfoLog',None,u,i,p,p)(obj,4096,None,log)
        raise ValueError(log.value)
for shader,src in zip([0x8b31,0x8b30],re.findall('"""(.*?)"""',source,re.S),strict=True):
    obj=fn(gl,'glCreateShader',u,u)(shader)
    s=c.c_char_p(src.strip().encode())
    fn(gl,'glShaderSource',None,u,i,p,p)(obj,1,c.byref(s),None)
    fn(gl,'glCompileShader',None,u)(obj)
    verify(obj,'Shader',0x8b81)
    fn(gl,'glAttachShader',None,u,u)(program,obj)
fn(gl,'glLinkProgram',None,u)(program)
verify(program,'Program',0x8b82)
print('Both shaders compiled and linked')
