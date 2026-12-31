package com.example.vlc_r

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment

class RemoteControlFragment : Fragment() {

    private var manager: VlcRemoteManager? = null

    /** Set by the host activity before the fragment is attached. */
    fun setRemoteManager(remoteManager: VlcRemoteManager) {
        manager = remoteManager
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_remote_control, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Fallback for previews / restoration where the activity did not set one.
        if (manager == null) {
            manager = VlcRemoteManager(
                http = HttpVlcClient(context = requireContext().applicationContext)
            )
        }

        // Bottom bar controls live in the host activity's layout.
        activity?.findViewById<ImageButton>(R.id.btn_play_pause)?.setOnClickListener {
            manager?.toggle()
        }
        activity?.findViewById<ImageButton>(R.id.btn_prev)?.setOnClickListener {
            manager?.previous()
        }
        activity?.findViewById<ImageButton>(R.id.btn_next)?.setOnClickListener {
            manager?.next()
        }

        // ----- Volume SeekBar -----
        view.findViewById<SeekBar>(R.id.seek_vol)?.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) manager?.volumeFromProgress(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )

        // ----- Seek time SeekBar -----
        view.findViewById<SeekBar>(R.id.seek_time)?.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) manager?.seekFromProgress(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )

        // ----- Subtitle & Audio toggle -----
        view.findViewById<CheckBox>(R.id.toggle_subtitle)?.setOnClickListener {
            manager?.toggleSubtitle()
        }
        view.findViewById<CheckBox>(R.id.toggle_audio)?.setOnClickListener {
            manager?.toggleAudioTrack()
        }

        // ----- Track navigation -----
        view.findViewById<ImageButton>(R.id.btn_prev_track)?.setOnClickListener {
            manager?.previous()
        }
        view.findViewById<ImageButton>(R.id.btn_next_track)?.setOnClickListener {
            manager?.next()
        }

        // ----- Connection settings (Wi-Fi / Hotspot or Bluetooth) -----
        view.findViewById<Button>(R.id.btn_connection)?.setOnClickListener {
            (activity as? MainActivity)?.showConnectionSettings()
        }

        // ----- VLC reachability status & manual test -----
        val statusView = view.findViewById<TextView>(R.id.tv_connection_status)
        view.findViewById<Button>(R.id.btn_test_connection)?.setOnClickListener {
            runConnectionTest(statusView)
        }
        runConnectionTest(statusView)

        // ----- Folder selection (placeholder) -----
        view.findViewById<Button>(R.id.btn_folder)?.setOnClickListener {
            Toast.makeText(
                requireContext(),
                "Folder select (not implemented yet)",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun runConnectionTest(statusView: TextView) {
        statusView.text = getString(R.string.testing_connection)
        statusView.setTextColor(Color.DKGRAY)
        manager?.testConnection { ok, message ->
            if (isAdded) {
                statusView.text = message
                statusView.setTextColor(Color.parseColor(if (ok) "#2E7D32" else "#C62828"))
            }
        }
    }
}
