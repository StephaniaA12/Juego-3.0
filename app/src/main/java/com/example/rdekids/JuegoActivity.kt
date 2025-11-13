package com.example.rdekids

import android.content.Context
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import com.airbnb.lottie.LottieAnimationView
import com.example.rdekids.data.JuegoDAO
import com.example.rdekids.data.GoogleSheetsService
import com.example.rdekids.data.SessionManager
import com.example.rdekids.data.room.AppDatabase
import com.example.rdekids.data.room.entities.Puntaje
import com.example.rdekids.worker.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.*
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import android.content.Intent

class JuegoActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var dao: JuegoDAO
    private lateinit var tvPuntaje: TextView
    private lateinit var tvNivel: TextView
    private lateinit var tvPregunta: TextView
    private lateinit var tvDialogo: TextView
    private lateinit var imgAvatar: ImageView
    private lateinit var btn1: AppCompatButton
    private lateinit var btn2: AppCompatButton
    private lateinit var btn3: AppCompatButton
    private lateinit var confettiView: LottieAnimationView

    private var puntaje = 0
    private var nivel = 1
    private lateinit var tts: TextToSpeech
    private var mediaPlayer: MediaPlayer? = null
    private var vidas = 3
    private lateinit var corazones: List<ImageView>

    private val preguntas = mutableListOf(
        Quad("¿Qué debe contener una mochila de emergencia?", listOf("Juguetes", "Botiquín", "Ropa sucia"), 1, "antes"),
        Quad("Durante un sismo, ¿qué debes hacer?", listOf("Correr afuera", "Cubrirte y agacharte", "Saltar"), 1, "durante"),
        Quad("Después del sismo, debes:", listOf("Revisar heridos", "Encender fogatas", "Irse sin chequear"), 0, "despues")
    )

    private var actual = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_juego)

        dao = JuegoDAO(this)
        tts = TextToSpeech(this, this)

        tvPuntaje = findViewById(R.id.tvPuntaje)
        tvNivel = findViewById(R.id.tvNivel)
        tvPregunta = findViewById(R.id.tvPregunta)
        tvDialogo = findViewById(R.id.tvDialogo)
        imgAvatar = findViewById(R.id.imgAvatar)
        btn1 = findViewById(R.id.btnRespuesta1)
        btn2 = findViewById(R.id.btnRespuesta2)
        btn3 = findViewById(R.id.btnRespuesta3)
        confettiView = findViewById(R.id.confettiView)

        // Música de fondo
        mediaPlayer = MediaPlayer.create(this, R.raw.jazz)
        mediaPlayer?.isLooping = true
        val sonidoActivo = getSharedPreferences("ConfiguracionJuego", Context.MODE_PRIVATE)
            .getBoolean("sonido", true)
        if (sonidoActivo) mediaPlayer?.start()

        mostrarPregunta()

        val faseSeleccionada = intent.getStringExtra("faseSeleccionada")
        if (faseSeleccionada != null) {
            preguntas.retainAll { it.fase == faseSeleccionada }
        }

        val anim = AnimationUtils.loadAnimation(this, android.R.anim.fade_in)

        val respuestaClick: (Int) -> Unit = { index ->
            val q = preguntas[actual]
            val correcta = index == q.correct
            manejarRespuesta(correcta, q.fase)
            actual++

            if (actual < preguntas.size) {
                mostrarPregunta()
            } else {
                terminarJuego()
            }
        }

        btn1.setOnClickListener { it.startAnimation(anim); respuestaClick(0) }
        btn2.setOnClickListener { it.startAnimation(anim); respuestaClick(1) }
        btn3.setOnClickListener { it.startAnimation(anim); respuestaClick(2) }

        // Parallax
        val parallax = findViewById<View>(R.id.parallaxBg)
        var lastX = 0f
        parallax.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - lastX
                    v.translationX = (v.translationX + dx / 40).coerceIn(-50f, 50f)
                    lastX = ev.x
                }
                MotionEvent.ACTION_DOWN -> lastX = ev.x
                MotionEvent.ACTION_UP -> v.animate().translationX(0f).setDuration(300).start()
            }
            true
        }
        corazones = listOf(
            findViewById(R.id.corazon1),
            findViewById(R.id.corazon2),
            findViewById(R.id.corazon3)
        )

    }

    private fun mostrarPregunta() {
        if (actual >= preguntas.size) {
            terminarJuego()
            return
        }
        val q = preguntas[actual]
        tvPregunta.text = q.pregunta
        btn1.text = q.opciones[0]
        btn2.text = q.opciones[1]
        btn3.text = q.opciones[2]
        hablar(q.pregunta)
        imgAvatar.setImageResource(R.drawable.avatar_neutral)
        tvDialogo.text = "¿Qué harías?"
        tvNivel.text = "Nivel ${IAHelper.nivelDesdePuntaje(puntaje)}"
        tvPuntaje.text = "Puntaje: $puntaje"
    }

    private fun manejarRespuesta(correcta: Boolean, fase: String) {
        val msg = IAHelper.mensaje(correcta, fase)
        animarTexto(tvDialogo, msg)
        hablar(msg)

        imgAvatar.setImageResource(
            if (correcta) R.drawable.avatar_feliz else R.drawable.avatar_triste
        )

        if (correcta) {
            puntaje += 10
        } else {
            puntaje = (puntaje - 5).coerceAtLeast(0)
            vidas--

            if (vidas in 0 until corazones.size) {
                animarCorazonPerdido(vidas)
            } else {
                actualizarVidas()
            }

            if (vidas <= 0) {
                terminarJuego()
                return
            }
        }

        tvPuntaje.text = "Puntaje: $puntaje"
        tvNivel.text = "Nivel ${IAHelper.nivelDesdePuntaje(puntaje)}"

        dao.guardarPuntaje(puntaje)

        val usuarioActual = SessionManager.obtenerUsuario(this) ?: "Invitado"
        GoogleSheetsService.enviarDatos(usuarioActual, puntaje)

        // Guardar puntaje offline
        val p = Puntaje(usuario = usuarioActual, puntaje = puntaje, synced = false)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                AppDatabase.getDatabase(this@JuegoActivity)
                    .puntajeDao()
                    .insert(p)
            } catch (e: Exception) {
                Log.e("JuegoActivity", "Error guardando puntaje: ${e.message}")
            }
        }

        // Encolar sincronización automática
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val syncRequest = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this).enqueue(syncRequest)
    }


    private fun animarCorazonPerdido(index: Int) {
        val corazon = corazones[index]
        val anim = AnimationUtils.loadAnimation(this, R.anim.corazon_perdido)

        corazon.startAnimation(anim)

        // Luego de la animación, mostrar vacío
        corazon.postDelayed({
            corazon.setImageResource(R.drawable.corazon_vacio)
        }, 800)
    }


    private fun mostrarConfetti() {
        confettiView.visibility = View.VISIBLE
        confettiView.playAnimation()
        confettiView.addAnimatorUpdateListener {
            if (!confettiView.isAnimating) confettiView.visibility = View.GONE
        }
    }

    private fun terminarJuego() {
        val victory = MediaPlayer.create(this, R.raw.victoria)
        victory.start()

        dao.guardarPartida()

        val usuarioActual = SessionManager.obtenerUsuario(this) ?: "Invitado"
        GoogleSheetsService.enviarDatos(usuarioActual, puntaje)

        val p = Puntaje(usuario = usuarioActual, puntaje = puntaje, synced = false)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                AppDatabase.getDatabase(this@JuegoActivity)
                    .puntajeDao()
                    .insert(p)
            } catch (e: Exception) {
                Log.e("JuegoActivity", "Error guardando puntaje: ${e.message}")
            }
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val syncRequest = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this).enqueue(syncRequest)

        val puntajeMaximo = preguntas.size * 10

        if (puntaje == puntajeMaximo) {
            mostrarConfetti()
            Toast.makeText(this, "¡Perfecto! Puntaje máximo: $puntaje", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "¡Juego terminado! Puntaje: $puntaje", Toast.LENGTH_LONG).show()
        }
        val intent = Intent(this, SeleccionObjetosActivity::class.java)
        intent.putExtra("faseSeleccionada", preguntas.last().fase)
        startActivity(intent)
        finish()
    }


    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("es", "ES")
        } else {
            Log.e("JuegoActivity", "Error al inicializar TextToSpeech")
        }
    }

    private fun actualizarVidas() {
        for (i in corazones.indices) {
            corazones[i].setImageResource(
                if (i < vidas) R.drawable.corazon_lleno
                else R.drawable.corazon_vacio
            )
        }
    }

    private fun animarTexto(tv: TextView, texto: String, delay: Long = 35L) {
        tv.text = ""
        var i = 0
        val handler = android.os.Handler(mainLooper)
        val runnable = object : Runnable {
            override fun run() {
                if (i < texto.length) {
                    tv.text = texto.substring(0, i + 1)
                    i++
                    handler.postDelayed(this, delay)
                }
            }
        }
        handler.post(runnable)
    }

    private fun hablar(text: String) {
        if (!::tts.isInitialized) return
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tts1")
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.stop()
        tts.shutdown()
        mediaPlayer?.stop()
        mediaPlayer?.release()
    }

    data class Quad(
        val pregunta: String,
        val opciones: List<String>,
        val correct: Int,
        val fase: String
    )
}
