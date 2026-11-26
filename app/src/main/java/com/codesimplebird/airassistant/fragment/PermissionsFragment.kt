/*
 * Copyright 2022 The TensorFlow Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *             http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.codesimplebird.airassistant.fragment

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.Navigation
import com.codesimplebird.airassistant.MainActivity
import com.codesimplebird.airassistant.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

private val PERMISSIONS_REQUIRED = arrayOf(Manifest.permission.CAMERA)

class PermissionsFragment : Fragment() {

    private var hasAutoRequested = false
    private var navigatedToCamera = false

    private val requestPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted: Boolean ->
            if (isGranted) {
                (activity as? MainActivity)?.startHandGestureServiceIfPermitted()
                navigateToCamera()
            } else {
                val prefs = requireContext().getSharedPreferences("app_session", Context.MODE_PRIVATE)
                val askedBefore = prefs.getBoolean("camera_asked_before", false)
                prefs.edit().putBoolean("camera_asked_before", true).apply()
                val permanentlyDenied = askedBefore && !shouldShowRequestPermissionRationale(
                    Manifest.permission.CAMERA
                )
                if (permanentlyDenied) {
                    showSettingsGuideDialog()
                } else {
                    Toast.makeText(
                        context,
                        R.string.permission_denied,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hasAutoRequested = savedInstanceState?.getBoolean(KEY_AUTO_REQUESTED, false) ?: false
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_permissions, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<View>(R.id.btn_grant_camera).setOnClickListener {
            requestCameraOrOpenSettings()
        }
        if (hasPermissions(requireContext())) {
            (activity as? MainActivity)?.startHandGestureServiceIfPermitted()
            navigateToCamera()
        } else if (!hasAutoRequested) {
            hasAutoRequested = true
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasPermissions(requireContext())) {
            (activity as? MainActivity)?.startHandGestureServiceIfPermitted()
            navigateToCamera()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_AUTO_REQUESTED, hasAutoRequested)
    }

    private fun requestCameraOrOpenSettings() {
        if (hasPermissions(requireContext())) {
            navigateToCamera()
            return
        }
        if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun navigateToCamera() {
        if (navigatedToCamera) return
        navigatedToCamera = true
        viewLifecycleOwner.lifecycleScope.launchWhenStarted {
            Navigation.findNavController(
                requireActivity(),
                R.id.fragment_container
            ).navigate(
                R.id.action_permissions_to_camera
            )
        }
    }

    /** 相机权限永久拒绝：引导去系统设置开启 */
    private fun showSettingsGuideDialog() {
        if (!isAdded) return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.permission_required)
            .setMessage(R.string.permission_guide_settings)
            .setPositiveButton(R.string.button_go_settings) { _, _ ->
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${requireContext().packageName}")
                    )
                )
            }
            .setNegativeButton(R.string.button_close, null)
            .show()
    }

    companion object {
        private const val KEY_AUTO_REQUESTED = "auto_requested"

        /** Convenience method used to check if all permissions required by this app are granted */
        fun hasPermissions(context: Context) = PERMISSIONS_REQUIRED.all {
            ContextCompat.checkSelfPermission(
                context,
                it
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
}
