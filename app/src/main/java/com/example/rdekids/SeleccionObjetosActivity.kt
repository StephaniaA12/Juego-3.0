package com.example.rdekids

import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.view.animation.AnimationUtils
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.airbnb.lottie.LottieAnimationView

class SeleccionObjetosActivity : AppCompatActivity() {

    private lateinit var tvPuntaje: TextView
    private lateinit var tvVidas: TextView
    private lateinit var tvFase: TextView
    private lateinit var confettiView: LottieAnimationView
    private lateinit var btnConfirmar: Button
    private lateinit var cbBotiquin: CheckBox
    private lateinit var cbLinterna: CheckBox
    private lateinit var cbPelota: CheckBox
    private lateinit var cbAgua: CheckBox
    private lateinit var corazones: List<ImageView>

    private var puntaje = 0
    private var vidas = 3
    private lateinit var fase: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_seleccion_objetos)

        // Recuperar datos de la trivia
        puntaje = intent.getIntExtra("puntajeActual", 0)
        vidas = intent.getIntExtra("vidasActuales", 3)
        fase = intent.getStringExtra("faseSeleccionada") ?: "antes"

        tvPuntaje = findViewById(R.id.tvPuntaje)
        tvVidas = findViewById(R.id.Vidas)
        tvFase = findViewById(R.id.Fase)
        confettiView = findViewById(R.id.confettiView)
        btnConfirmar = findViewById(R.id.Confirmar)

        cbBotiquin = findViewById(R.id.Botiquin)
        cbLinterna = findViewById(R.id.Linterna)
        cbPelota = findViewById(R.id.Pelota)
        cbAgua = findViewById(R.id.Agua)

        corazones = listOf(
            findViewById(R.id.corazon1),
            findViewById(R.id.corazon2),
            findViewById(R.id.corazon3)
        )

        actualizarUI()

        btnConfirmar.setOnClickListener {
            verificarRespuestas()
        }
    }

    private fun actualizarUI() {
        tvPuntaje.text = "Puntaje: $puntaje"
        tvVidas.text = "Vidas: $vidas"
        tvFase.text = "Fase: ${fase.uppercase()}"

        for (i in corazones.indices) {
            corazones[i].setImageResource(
                if (i < vidas) R.drawable.corazon_lleno else R.drawable.corazon_vacio
            )
        }
    }

    private fun verificarRespuestas() {
        val seleccionCorrecta = cbBotiquin.isChecked && cbAgua.isChecked && !cbPelota.isChecked

        if (seleccionCorrecta) {
            puntaje += 10
            mostrarConfetti()
            Toast.makeText(this, "¡Muy bien! Objetos correctos", Toast.LENGTH_SHORT).show()
        } else {
            vidas--
            Toast.makeText(this, "¡Oops! Algunos objetos no son útiles", Toast.LENGTH_SHORT).show()
        }

        actualizarUI()

        if (vidas <= 0) {
            terminarNivel()
        }
    }

    private fun mostrarConfetti() {
        confettiView.visibility = android.view.View.VISIBLE
        confettiView.playAnimation()
        confettiView.addAnimatorUpdateListener {
            if (!confettiView.isAnimating) confettiView.visibility = android.view.View.GONE
        }
    }

    private fun terminarNivel() {
        val loseSound = MediaPlayer.create(this, R.raw.perder)
        loseSound.start()

        Toast.makeText(this, "Juego terminado. Puntaje: $puntaje", Toast.LENGTH_LONG).show()

        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finish()
    }
}
