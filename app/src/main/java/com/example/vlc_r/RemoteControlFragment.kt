package com.example.vlc_r

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.Toast
import androidx.fragment.app.Fragment
import kotlinx.android.synthetic.remote_control.fragment_remote_control.*
import kotlinx.android.synthetic.main.activity_main.*

class RemoteControlFragment : Fragment() {

    private var manager: VlcRemoteManager? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.fragment_remote_control, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialise the remote manager (BT or HTTP – here we start with BT)
        manager = VlcRemoteManager()

        // ----- Quick‑control bottom bar -----
        view.btn_play_pause.setOnClickListener { manager?.toggle() }   // you can add a toggle method later

        view.btn_prev.setOnClickListener { manager?.previous() }
        view.btn_next.setOnClickListener { manager?.next() }

        // ----- Volume SeekBar -----
        view.seek_vol.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) manager?.volumeFromProgress(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )

        // ----- Seek time SeekBar -----
        view.seek_time.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) manager?.seekFromProgress(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            }
        )

        // ----- Subtitle & Audio toggle -----
        view.toggle_subtitle.setOnClickListener { manager?.toggleSubtitle() }
        view.toggle_audio.setOnClickListener { manager?.toggleAudioTrack() }

        // ----- Track navigation -----
        view.btn_prev_track.setOnClickListener { manager?.previous() }
        view.btn_next_track.setOnClickListener { manager?.next() }

        // ----- Folder selection (placeholder) -----
        view.btn_folder.setOnClickListener { Toast.makeText(requireContext(), "Folder select (not implemented yet)", Toast.LENGTH_SHORT).show() }
    }
}