package com.music.laya.proxy

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.music.laya.MainActivity

/** Restarts in a new process so native WireGuard and all transports are re-created together. */
class AppProxyRelaunchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val oldPid = intent.getIntExtra(EXTRA_OLD_PID, -1)
        if (oldPid <= 0 || oldPid == Process.myPid()) {
            finish()
            return
        }
        Process.killProcess(oldPid)
        Handler(Looper.getMainLooper()).postDelayed({
            if (isFinishing || isDestroyed) return@postDelayed
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                },
            )
            finish()
        }, 450L)
    }

    companion object {
        private const val EXTRA_OLD_PID = "com.music.laya.proxy.previous_process_pid"
        private const val PROCESS_SUFFIX = ":proxy_relaunch"

        fun restartFrom(activity: Activity) {
            activity.startActivity(
                Intent(activity, AppProxyRelaunchActivity::class.java).apply {
                    putExtra(EXTRA_OLD_PID, Process.myPid())
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                },
            )
            activity.finish()
        }

        fun isRelaunchProcess(context: Context): Boolean {
            val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Application.getProcessName()
            } else {
                (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
                    ?.runningAppProcesses
                    ?.firstOrNull { it.pid == Process.myPid() }
                    ?.processName
            }
            return processName == context.packageName + PROCESS_SUFFIX
        }
    }
}
