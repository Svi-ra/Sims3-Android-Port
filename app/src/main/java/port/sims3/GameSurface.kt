package port.sims3

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.util.Log
import java.nio.ByteBuffer
import java.nio.IntBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs

/**
 * The game screen on the graphics processor: the frame of the core is enlarged by a whole number and gets the light of the hour and of lamps.
 * The numbers of the light come from the core (Light.kt), which has the same formula in Kotlin for tests; change both.
 */
class GameSurface(context: Context, private val game: Game, private val failed: () -> Unit) : GLSurfaceView(context) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        preserveEGLContextOnPause = true
        setRenderer(Painter())
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    private inner class Painter : Renderer {
        private val shot = Shot()
        private var program = 0
        private val textures = IntArray(4)
        private var groundWidth = 0; private var groundHeight = 0
        private val places = HashMap<String, Int>()
        private fun place(name: String) = places.getOrPut(name) { glGetUniformLocation(program, name) }

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            places.clear(); groundWidth = 0; program = 0
            try { program = link(VERTEX, FRAGMENT) } catch (e: IllegalStateException) { Log.e(TAG, "shader", e); post(failed); return }
            glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
            glGenTextures(4, textures, 0)
            for (i in 0..3) {
                glActiveTexture(GL_TEXTURE0 + i); glBindTexture(GL_TEXTURE_2D, textures[i])
                val filter = if (i == GROUND) GL_LINEAR else GL_NEAREST
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter)
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
                if (i == FRAME) glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, Game.W, Game.H) else if (i != GROUND) glTexStorage2D(GL_TEXTURE_2D, 1, GL_R8, Game.W, Game.H)
            }
            glUseProgram(program)
            for ((i, n) in listOf("frame", "foot", "glass", "ground").withIndex()) glUniform1i(place(n), i)
            Log.i(TAG, "OpenGL: ${glGetString(GL_RENDERER)}, ${glGetString(GL_VERSION)}")
        }
        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = glViewport(0, 0, width, height)

        override fun onDrawFrame(gl: GL10?) {
            if (program == 0) return
            game.copyShot(shot)
            fun plane(unit: Int, bytes: ByteArray) { glActiveTexture(GL_TEXTURE0 + unit); glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, Game.W, Game.H, GL_RED, GL_UNSIGNED_BYTE, ByteBuffer.wrap(bytes)) }
            glActiveTexture(GL_TEXTURE0 + FRAME)
            // 0xAARRGGBB as bytes is blue, green, red: the shader turns it round
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, Game.W, Game.H, GL_RGBA, GL_UNSIGNED_BYTE, IntBuffer.wrap(shot.pixels))
            glUniform1i(place("lit"), if (shot.lit) 1 else 0)
            if (shot.lit) {
                plane(FOOT, shot.foot); plane(GLASS, shot.glass)
                glActiveTexture(GL_TEXTURE0 + GROUND)
                val bytes = ByteBuffer.wrap(shot.ground)
                if (shot.width != groundWidth || shot.height != groundHeight) {
                    groundWidth = shot.width; groundHeight = shot.height
                    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGB8, groundWidth, groundHeight, 0, GL_RGB, GL_UNSIGNED_BYTE, bytes)
                } else glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, groundWidth, groundHeight, GL_RGB, GL_UNSIGNED_BYTE, bytes)
                glUniform3fv(place("toU"), 1, shot.toU, 0); glUniform3fv(place("toV"), 1, shot.toV, 0)
                glUniform2f(place("groundSize"), groundWidth.toFloat(), groundHeight.toFloat())
                glUniform3fv(place("sky"), 1, shot.sky, 0); glUniform1f(place("night"), shot.night); glUniform1f(place("windows"), shot.windows)
                glUniform1i(place("halosCount"), shot.halosCount); if (shot.halosCount > 0) glUniform4fv(place("halos"), shot.halosCount * 2, shot.halos, 0)
            }
            glDrawArrays(GL_TRIANGLES, 0, 3)
            if (checks) check(shot.expected ?: shot.pixels)
        }

        /** `adb shell setprop log.tag.GameLight DEBUG` before the start: every frame is read back and compared with the formula of the core. */
        private fun check(expected: IntArray) {
            val w = width; val h = height; val all = IntBuffer.allocate(w * h); var most = 0; var wrong = 0
            glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, all)
            for (y in 0 until h) for (x in 0 until w) {
                val a = all[(h - 1 - y) * w + x]; val e = expected[x * Game.W / w + y * Game.H / h * Game.W]
                val d = maxOf(abs((a and 255) - (e shr 16 and 255)), abs((a shr 8 and 255) - (e shr 8 and 255)), abs((a shr 16 and 255) - (e and 255)))
                if (d > most) most = d; if (d > 2) wrong++
            }
            Log.i(CHECK, "${w}x$h ${if (shot.lit) "lit" else "plain"} night=${shot.night}: greatest difference $most, more than 2 in $wrong of ${w * h}")
        }

        private fun link(vertex: String, fragment: String): Int {
            val p = glCreateProgram(); val done = IntArray(1)
            for ((kind, text) in listOf(GL_VERTEX_SHADER to vertex, GL_FRAGMENT_SHADER to fragment)) {
                val s = glCreateShader(kind); glShaderSource(s, text); glCompileShader(s); glGetShaderiv(s, GL_COMPILE_STATUS, done, 0)
                check(done[0] != 0) { glGetShaderInfoLog(s) }
                glAttachShader(p, s); glDeleteShader(s)
            }
            glLinkProgram(p); glGetProgramiv(p, GL_LINK_STATUS, done, 0); check(done[0] != 0) { glGetProgramInfoLog(p) }
            return p
        }
    }

    companion object {
        private const val TAG = "Game"; private const val CHECK = "GameLight"
        val checks = Log.isLoggable(CHECK, Log.DEBUG)
        private const val FRAME = 0; private const val FOOT = 1; private const val GLASS = 2; private const val GROUND = 3
        /** `setprop log.tag.GameNoGL DEBUG` shows the way of phones without it. */
        fun isPossible(context: Context) = !Log.isLoggable("GameNoGL", Log.DEBUG) && (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x30000

        private const val VERTEX = """#version 300 es
            out highp vec2 at;
            void main() {
                vec2 corner = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
                at = vec2(corner.x, 1.0 - corner.y) * vec2(240.0, 320.0);
                gl_Position = vec4(corner * 2.0 - 1.0, 0.0, 1.0);
            }"""
        // everything is counted once for a pixel of the game, so the light has the same pixels as the pictures
        private const val FRAGMENT = """#version 300 es
            precision highp float; precision highp int; precision highp sampler2D;
            in vec2 at; out vec4 shown;
            uniform sampler2D frame, foot, glass, ground;
            uniform bool lit; uniform vec3 toU, toV, sky; uniform vec2 groundSize; uniform float night, windows;
            uniform int halosCount; uniform vec4 halos[${Shot.MOST * 2}];
            const vec3 PANE = vec3(1.0, 0.84, 0.50);
            void main() {
                ivec2 p = clamp(ivec2(at), ivec2(0), ivec2(239, 319));
                vec3 c = texelFetch(frame, p, 0).bgr;
                if (!lit) { shown = vec4(c, 1.0); return; }
                int f = int(texelFetch(foot, p, 0).r * 255.0 + 0.5);
                if (f == 255) { shown = vec4(c, 1.0); return; }
                vec2 q = vec2(p) + 0.5;
                vec3 light = sky;
                if (f != 254) { vec3 m = vec3(q.x, q.y + float(f), 1.0); light = texture(ground, vec2(dot(toU, m), dot(toV, m)) / groundSize).rgb * (255.0 / 128.0); }
                float gray = dot(c, vec3(0.30, 0.59, 0.11));
                c = mix(c, vec3(gray), night * 0.22) * light;
                float g = texelFetch(glass, p, 0).r * 255.0;
                if (g > 0.5) c = mix(c, min(vec3(1.0), PANE * (0.45 + 0.75 * gray)), clamp((windows * 255.0 - g) / 24.0, 0.0, 1.0) * (0.75 + 0.25 * night));
                if (f != 254) for (int i = 0; i < halosCount; i++) {
                    vec4 a = halos[i * 2];
                    if (f > 0 && float(p.y + f) > a.w + 10.0) continue;
                    vec2 d = q - a.xy; float k = max(0.0, 1.0 - dot(d, d) / (a.z * a.z));
                    c += halos[i * 2 + 1].rgb * k * k;
                }
                shown = vec4(min(c, vec3(1.0)), 1.0);
            }"""
    }
}
