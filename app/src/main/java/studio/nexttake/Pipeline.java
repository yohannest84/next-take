package studio.nexttake;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.view.Surface;
import java.nio.*;
import static android.opengl.EGL14.*;
import static android.opengl.GLES30.*;

/** Runs exclusively on the camera thread. Only camera pixels enter this pipeline. */
final class Pipeline {
    private EGLDisplay display;
    private EGLConfig config;
    private EGLContext context;
    private EGLSurface screen, movie;
    private SurfaceTexture texture;
    Surface input;
    private final int[] textures = new int[2];
    private final float[] transform = new float[16];
    private int program, rotation;
    private int matrixLoc, turnLoc, mirrorLoc, mixLoc;
    private boolean selfie;
    float amount=1;
    int assist;
    float threshold=.95f;
    boolean previewOnly,mirrorVideo;
    private int aidLoc,thresholdLoc,balanceLoc;
    final float[] wbGain={1,1,1};

    private static final String VERT = """
        attribute vec2 p;
        uniform mat4 producer;
        uniform int turn;
        uniform float mirror;
        varying highp vec2 uv;
        void main() {
            gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
            vec2 q = p - 0.5;
            q.x *= mirror;
            if (turn == 90) q = vec2(-q.y, q.x);
            else if (turn == 270) q = vec2(q.y, -q.x);
            else if (turn == 180) q = -q;
            uv = (producer * vec4(q + 0.5, 0.0, 1.0)).xy;
        }
        """;
    private static final String FRAG = """
        #extension GL_OES_EGL_image_external : require
        #extension GL_OES_standard_derivatives : enable
        precision highp float;
        uniform highp samplerExternalOES frame;
        uniform highp sampler2D cube;
        uniform vec3 lowBound, highBound, wbGain;
        uniform float sizeLut, tiles, strength;
        uniform int assist;
        uniform float threshold;
        varying highp vec2 uv;
        vec3 slice(float b, vec2 rg) {
            vec2 origin = vec2(mod(b,tiles),floor(b/tiles));
            return texture2D(cube,(origin+(rg+0.5)/sizeLut)/tiles).rgb;
        }
        void main() {
            vec3 c = clamp(texture2D(frame, uv).rgb * wbGain,0.0,1.0);
            vec3 t = clamp((c - lowBound)/(highBound - lowBound),0.0,1.0)*(sizeLut-1.0);
            vec3 grade = mix(slice(floor(t.b),t.rg),slice(ceil(t.b),t.rg),fract(t.b));
            vec3 outColor=mix(c,grade,strength);
            float y=dot(c,vec3(.2126,.7152,.0722));
            float edge=length(vec2(dFdx(y),dFdy(y)));
            if(assist==1 && y>=threshold){
                outColor=vec3(step(.5,fract((gl_FragCoord.x+gl_FragCoord.y)/20.0)));
            }else if(assist==2){
                outColor=y<.03?vec3(.47,.10,.82):y<.1?vec3(.12,.3,.95):
                    y>.96?vec3(1.,.1,.07):y>.87?vec3(1.,.94,.1):
                    y>.55 && y<.65?vec3(1.,.55,.75):
                    y>.38 && y<.45?vec3(.1,.85,.34):vec3(y);
            }else if(assist==3 && edge>.08)outColor=vec3(.15,1.,.39);
            gl_FragColor = vec4(outColor,1.0);
        }
        """;
    static void check(boolean ok) {
        if(!ok) throw new IllegalStateException("Graphics error " + Integer.toHexString(eglGetError()));
    }
    static int shader(int type,String src) {
        int id=glCreateShader(type);
        glShaderSource(id,src);
        glCompileShader(id);
        int[] ok=new int[1];
        glGetShaderiv(id,GL_COMPILE_STATUS,ok,0);
        if(ok[0]==0) throw new IllegalStateException(glGetShaderInfoLog(id));
        return id;
    }
    private EGLSurface window(Surface s) {
        EGLSurface out=eglCreateWindowSurface(display,config,s,new int[]{EGL_NONE},0);
        check(out!=null && out!=EGL_NO_SURFACE);
        return out;
    }
    private void bind(EGLSurface surface) {
        check(eglMakeCurrent(display,surface,surface,context));
    }
    private int loc(String key) { return glGetUniformLocation(program,key); }

    void open(Surface preview, int w, int h, int degrees, boolean front, Look lut, Runnable listener) {
        rotation=degrees; selfie=front;
        display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
        int[] tmp=new int[2];
        check(eglInitialize(display,tmp,0,tmp,1));
        EGLConfig[] configs=new EGLConfig[1];
        int[] attrs={EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,
            EGL_RENDERABLE_TYPE,0x40,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,0x3142,1,EGL_NONE};
        check(eglChooseConfig(display,attrs,0,configs,0,1,tmp,0) && tmp[0]>0);
        config=configs[0];
        context=eglCreateContext(display,config,EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,3,EGL_NONE},0);
        screen=window(preview); bind(screen);
        program=glCreateProgram();
        glAttachShader(program,shader(GL_VERTEX_SHADER,VERT));
        glAttachShader(program,shader(GL_FRAGMENT_SHADER,FRAG));
        glLinkProgram(program);
        glGetProgramiv(program,GL_LINK_STATUS,tmp,0);
        if(tmp[0]==0) throw new IllegalStateException(glGetProgramInfoLog(program));
        glUseProgram(program);
        FloatBuffer points=ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer();
        points.put(new float[]{0,0,2,0,0,2}).rewind();
        glGenBuffers(1,tmp,0);
        glBindBuffer(GL_ARRAY_BUFFER,tmp[0]);
        glBufferData(GL_ARRAY_BUFFER,24,points,GL_STATIC_DRAW);
        int position=glGetAttribLocation(program,"p");
        glEnableVertexAttribArray(position);
        glVertexAttribPointer(position,2,GL_FLOAT,false,0,0);
        matrixLoc=loc("producer"); turnLoc=loc("turn"); mirrorLoc=loc("mirror"); mixLoc=loc("strength");
        balanceLoc=loc("wbGain"); aidLoc=loc("assist"); thresholdLoc=loc("threshold");
        glUniform1i(loc("frame"),0); glUniform1i(loc("cube"),1);
        glGenTextures(2,textures,0);
        glActiveTexture(GL_TEXTURE0);
        int target=GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
        glBindTexture(target,textures[0]);
        params(target);
        texture=new SurfaceTexture(textures[0]);
        texture.setDefaultBufferSize(w,h);
        texture.setOnFrameAvailableListener(t -> listener.run(), new android.os.Handler(android.os.Looper.myLooper()));
        input=new Surface(texture);
        grade(lut);
    }
    static void params(int target) {
        glTexParameteri(target,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(target,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(target,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(target,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    }
    void grade(Look look) {
        bind(screen);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D,textures[1]);
        params(GL_TEXTURE_2D);
        glPixelStorei(GL_UNPACK_ALIGNMENT,1);
        // Blue slices in a square atlas allow trilinear interpolation even on
        // drivers that support external camera textures only with GLSL ES 1.00.
        int tiles=(int)Math.ceil(Math.sqrt(look.n)), side=tiles*look.n;
        ByteBuffer pixels=ByteBuffer.allocateDirect(3*side*side);
        for(int z=0;z<look.n;z++) for(int y=0;y<look.n;y++) {
            pixels.position(3*((z/tiles*look.n+y)*side+z%tiles*look.n));
            pixels.put(look.data,(z*look.n+y)*look.n*3,look.n*3);
        }
        pixels.rewind();
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGB8,side,side,0,GL_RGB,GL_UNSIGNED_BYTE,pixels);
        glUniform1f(loc("tiles"),tiles);
        glUniform3fv(loc("lowBound"),1,look.min,0);
        glUniform3fv(loc("highBound"),1,look.max,0);
        glUniform1f(loc("sizeLut"),look.n);
        glActiveTexture(GL_TEXTURE0);
        if(glGetError()!=GL_NO_ERROR) throw new IllegalStateException("LUT upload failed");
    }
    void attach(Surface output) { movie=window(output); }
    void detach() {
        if(movie!=null) {
            eglMakeCurrent(display,screen,screen,context);
            eglDestroySurface(display,movie);
            movie=null;
        }
    }
    private boolean logged;
    void frame(boolean recording) {
        bind(screen);
        glActiveTexture(GL_TEXTURE0);
        texture.updateTexImage();
        texture.getTransformMatrix(transform);
        glUniformMatrix4fv(matrixLoc,1,false,transform,0);
        int turn=Orientation.remaining(transform,rotation);
        float unmirror=Orientation.unmirror(transform);
        if(!logged) {
            android.util.Log.i("NextTake","Camera stream: sensor="+rotation+", additional rotation="+turn+
                ", mirrored source="+(unmirror<0)+", front="+selfie);
            logged=true;
        }
        glUniform1i(turnLoc,turn);
        glUniform3fv(balanceLoc,1,wbGain,0);
        if(recording && movie!=null) {
            bind(movie);
            render(movie,selfie && mirrorVideo?-unmirror:unmirror);
        }
        bind(screen);
        render(screen,selfie?-unmirror:unmirror);
    }
    private final int[] dims=new int[2];
    private void render(EGLSurface dest, float mirror) {
        eglQuerySurface(display,dest,EGL_WIDTH,dims,0);
        eglQuerySurface(display,dest,EGL_HEIGHT,dims,1);
        glViewport(0,0,dims[0],dims[1]);
        glUniform1i(aidLoc,dest==movie?0:assist);
        glUniform1f(thresholdLoc,threshold);
        glUniform1f(mixLoc,dest==movie && previewOnly?0:amount);
        glUniform1f(mirrorLoc,mirror);
        glDrawArrays(GL_TRIANGLES,0,3);
        if(dest==movie) EGLExt.eglPresentationTimeANDROID(display,movie,System.nanoTime());
        check(eglSwapBuffers(display,dest));
    }
    void close() {
        if(input!=null) input.release();
        if(texture!=null) { texture.setOnFrameAvailableListener(null); texture.release(); }
        if(display!=null && display!=EGL_NO_DISPLAY) {
            detach();
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if(screen!=null) eglDestroySurface(display,screen);
            if(context!=null) eglDestroyContext(display,context);
            eglReleaseThread();
            eglTerminate(display);
        }
    }
}
