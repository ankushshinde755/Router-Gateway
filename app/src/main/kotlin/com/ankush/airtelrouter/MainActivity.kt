package com.ankush.airtelrouter

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.http.SslError
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.text.InputType
import android.text.TextUtils
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class MainActivity : Activity() {

    companion object {
        private const val KEY_ALIAS = "RouterPortalMasterKey_v1"
        private const val PREFS_SECURE = "router_portal_vault"
        private const val PREFS_LEGACY = "airtel_router_prefs"
        private const val PREFS_OLD_VAULT = "airtel_router_vault"
    }

    private lateinit var webView: WebView
    private lateinit var topBar: LinearLayout
    private lateinit var bottomDock: LinearLayout
    private lateinit var lockOverlay: LinearLayout
    private lateinit var lockStatusText: TextView
    private lateinit var unlockActionBtn: Button
    private lateinit var urlText: TextView
    private lateinit var statusBadge: TextView
    private lateinit var desktopBtn: Button
    private lateinit var lockToggleBtn: Button
    private lateinit var expandFab: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var vault: SecureVault

    private var gatewayIp = "192.168.1.1"
    private var currentUrl = "http://192.168.1.1"
    private var isDesktopMode = true
    private var isHudVisible = true
    private var autoLockOnMinimize = true
    private var isUnlocked = false
    private var isAuthInProgress = false
    private var isFirstUnlockDone = false
    private var hadSelfSignedSslError = false
    private val tabButtons = mutableListOf<Button>()

    private data class RouterTab(val label: String, val keywords: List<String>)

    private val routerTabs = listOf(
        RouterTab("Home", listOf("home", "overview", "dashboard", "summary")),
        RouterTab("Status", listOf("status", "system", "device info", "wan", "pon")),
        RouterTab("Wi-Fi", listOf("wlan", "wifi", "wi-fi", "wireless", "ssid")),
        RouterTab("Devices", listOf("dhcp", "client", "connected", "lan", "host", "associated")),
        RouterTab("Network", listOf("network", "internet", "broadband", "route", "nat")),
        RouterTab("Security", listOf("security", "firewall", "mac filter", "access control")),
        RouterTab("Reboot", listOf("reboot", "restart", "manage", "admin", "maintenance"))
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        vault = SecureVault(this)
        vault.migrateLegacyIfNeeded(this)
        autoLockOnMinimize = vault.get("auto_lock") != "false"

        val wifiLocked = bindProcessToWifi(this)
        val savedIp = vault.get("gateway_ip")
        val detectedIp = detectRouterGatewayIp(this)

        gatewayIp = when {
            !savedIp.isNullOrBlank() && isPrivateLanIp(savedIp) -> savedIp
            !detectedIp.isNullOrBlank() && isPrivateLanIp(detectedIp) -> detectedIp
            else -> "192.168.1.1"
        }
        currentUrl = "http://$gatewayIp"

        val rootFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0B0E14"))
        }

        rootFrame.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.ime()
                )
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft,
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,
                    insets.systemWindowInsetBottom
                )
            }
            insets
        }

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Compact Top Bar
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#131722"))
            setPadding(dp(12), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val accentStrip = View(this).apply {
            background = makeRoundRect(Color.parseColor("#2563EB"), dp(2).toFloat())
            val lp = LinearLayout.LayoutParams(dp(4), dp(28))
            lp.rightMargin = dp(8)
            layoutParams = lp
        }

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleText = TextView(this).apply {
            text = "Router Portal"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
        }

        statusBadge = TextView(this).apply {
            text = if (wifiLocked) "WI-FI LOCKED" else "OFFLINE"
            setTextColor(if (wifiLocked) Color.parseColor("#00E676") else Color.parseColor("#FF5252"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = makeRoundRect(
                if (wifiLocked) Color.parseColor("#133324") else Color.parseColor("#38161A"),
                dp(4).toFloat()
            )
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.leftMargin = dp(6)
            layoutParams = lp
        }

        titleRow.addView(titleText)
        titleRow.addView(statusBadge)

        urlText = TextView(this).apply {
            text = currentUrl
            setTextColor(Color.parseColor("#9AA4B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        infoCol.addView(titleRow)
        infoCol.addView(urlText)

        val autoFillBtn = makeCompactBtn("Auto-Fill", "#2563EB", "#FFFFFF", dp(6)) {
            if (!isUnlocked) {
                promptUnlock()
                return@makeCompactBtn
            }
            handleSafeAutoFill()
        }

        val vaultBtn = makeCompactBtn("Vault", "#1E2433", "#E2E8F0", dp(6)) {
            if (!isUnlocked) {
                promptUnlock()
            } else {
                showCredentialsDialog()
            }
        }

        val hideHudBtn = makeCompactBtn("Hide", "#1E2433", "#38BDF8", 0) {
            setHudVisible(false)
        }

        topBar.addView(accentStrip)
        topBar.addView(infoCol)
        topBar.addView(autoFillBtn)
        topBar.addView(vaultBtn)
        topBar.addView(hideHudBtn)

        // Progress Bar
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(3)
            )
        }

        // WebView
        webView = setupWebView()

        // Two-Tier Bottom Navigation Dock
        bottomDock = buildBottomDock()

        mainColumn.addView(topBar)
        mainColumn.addView(progressBar)
        mainColumn.addView(webView)
        mainColumn.addView(bottomDock)
        rootFrame.addView(mainColumn)

        // Floating Restore HUD Button
        expandFab = Button(this).apply {
            text = "UI"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            background = makeRoundRect(Color.parseColor("#2563EB"), dp(22).toFloat())
            visibility = View.GONE
            val lp = FrameLayout.LayoutParams(dp(44), dp(44))
            lp.gravity = Gravity.BOTTOM or Gravity.END
            lp.setMargins(0, 0, dp(16), dp(16))
            layoutParams = lp
            setOnClickListener { setHudVisible(true) }
        }
        rootFrame.addView(expandFab)

        // Fail-Closed Biometric / Face / PIN / Pattern Lock Overlay
        lockOverlay = buildLockOverlay()
        rootFrame.addView(lockOverlay)

        setContentView(rootFrame)
        registerModernBackNavigation()
        promptUnlock()
    }

    private fun handleSafeAutoFill() {
        val activeUrl = webView.url ?: ""
        val parsed = Uri.parse(activeUrl)
        val loadedHost = parsed.host ?: ""
        val scheme = parsed.scheme?.lowercase() ?: ""

        if (loadedHost != gatewayIp || !isPrivateLanIp(loadedHost)) {
            Toast.makeText(this, "Blocked: Not on router IP ($gatewayIp)", Toast.LENGTH_SHORT).show()
            return
        }

        val currentFingerprint = getRouterNetworkFingerprint()
        val pinnedFingerprint = vault.get("pinned_router_fp_$gatewayIp")
        val isUnencryptedOrSelfSigned = (scheme == "http" || hadSelfSignedSslError)

        // Trust-On-First-Use (TOFU) Router Identity & HTTP/Self-Signed Confirmation
        if (pinnedFingerprint != null && currentFingerprint != null && pinnedFingerprint == currentFingerprint) {
            executeAutoFillJs()
            return
        }

        val protoLabel = if (scheme == "http") "unencrypted HTTP" else "a self-signed TLS certificate"
        val sep = Character.toString(10.toChar()) + Character.toString(10.toChar())
        val warningLines = mutableListOf<String>()
        if (isUnencryptedOrSelfSigned) {
            warningLines.add("Connection to $gatewayIp is using $protoLabel.")
        }
        if (pinnedFingerprint != null && currentFingerprint != null && pinnedFingerprint != currentFingerprint) {
            warningLines.add("WARNING: The Wi-Fi router identity (BSSID/gateway signature) has changed since you last trusted $gatewayIp!")
        } else {
            warningLines.add("Confirm this is your trusted router before injecting saved credentials.")
        }
        warningLines.add("Tap 'Trust & Fill' to send credentials now and remember this router.")
        val warningMsg = warningLines.joinToString(sep)

        AlertDialog.Builder(this)
            .setTitle("Verify Router Before Auto-Fill")
            .setMessage(warningMsg)
            .setPositiveButton("Trust & Fill") { _, _ ->
                if (currentFingerprint != null) {
                    vault.put("pinned_router_fp_$gatewayIp", currentFingerprint)
                }
                executeAutoFillJs()
            }
            .setNeutralButton("Fill Once") { _, _ ->
                executeAutoFillJs()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun executeAutoFillJs() {
        val userB64 = Base64.encodeToString(
            (vault.get("user") ?: "admin").toByteArray(StandardCharsets.UTF_8),
            Base64.NO_WRAP
        )
        val passB64 = Base64.encodeToString(
            (vault.get("pass") ?: "").toByteArray(StandardCharsets.UTF_8),
            Base64.NO_WRAP
        )
        val hostB64 = Base64.encodeToString(
            gatewayIp.toByteArray(StandardCharsets.UTF_8),
            Base64.NO_WRAP
        )

        val js = """
            (function() {
                function b64Decode(str) {
                    return decodeURIComponent(escape(window.atob(str)));
                }
                var expectedHost = b64Decode('$hostB64');
                if (window.location.hostname !== expectedHost) return;
                var u = b64Decode('$userB64');
                var p = b64Decode('$passB64');
                var nativeSetter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                var inputs = document.querySelectorAll('input');
                for (var i = 0; i < inputs.length; i++) {
                    var t = (inputs[i].type || '').toLowerCase();
                    if (t === 'text' || t === 'email') {
                        nativeSetter.call(inputs[i], u);
                        inputs[i].dispatchEvent(new Event('input', { bubbles: true }));
                        inputs[i].dispatchEvent(new Event('change', { bubbles: true }));
                    } else if (t === 'password') {
                        nativeSetter.call(inputs[i], p);
                        inputs[i].dispatchEvent(new Event('input', { bubbles: true }));
                        inputs[i].dispatchEvent(new Event('change', { bubbles: true }));
                    }
                }
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
        Toast.makeText(this, "Filled saved credentials", Toast.LENGTH_SHORT).show()
    }

    private fun getRouterNetworkFingerprint(): String? {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            @Suppress("DEPRECATION")
            val wifiNet = cm.allNetworks.firstOrNull { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: return null

            val lp = cm.getLinkProperties(wifiNet)
            val dnsList = lp?.dnsServers?.mapNotNull { it.hostAddress }?.sorted()?.joinToString(",") ?: ""
            val routes = lp?.routes?.mapNotNull { it.gateway?.hostAddress }?.sorted()?.joinToString(",") ?: ""

            @Suppress("DEPRECATION")
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val bssid = wm?.connectionInfo?.bssid ?: ""

            val raw = "gw=$gatewayIp|bssid=$bssid|routes=$routes|dns=$dnsList"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(StandardCharsets.UTF_8))
            Base64.encodeToString(digest, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private fun buildBottomDock(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#131722"))
            setPadding(dp(8), dp(6), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )

            // Tier 1: Scrollable Router Section Pills
            val scroll = HorizontalScrollView(this@MainActivity).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            val pillRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            tabButtons.clear()
            routerTabs.forEachIndexed { index, tab ->
                val btn = Button(this@MainActivity).apply {
                    text = tab.label
                    isAllCaps = false
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTypeface(null, Typeface.BOLD)
                    setPadding(dp(12), dp(4), dp(12), dp(4))
                    minHeight = 0
                    minimumHeight = 0
                    minWidth = 0
                    minimumWidth = 0
                    val lp = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        dp(30)
                    )
                    if (index < routerTabs.size - 1) lp.rightMargin = dp(6)
                    layoutParams = lp
                    setOnClickListener {
                        highlightActiveTab(index)
                        navigateToRouterSection(tab)
                    }
                }
                tabButtons.add(btn)
                pillRow.addView(btn)
            }
            highlightActiveTab(0)

            scroll.addView(pillRow)
            addView(scroll)

            // Tier 2: Utility Action Row
            val utilRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = dp(6)
                layoutParams = lp
            }

            val backBtn = makeUtilBtn("Back", 0.85f, dp(5)) {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    Toast.makeText(this@MainActivity, "At start page", Toast.LENGTH_SHORT).show()
                }
            }

            desktopBtn = makeUtilBtn("Desktop: ON", 1.15f, dp(5)) {
                isDesktopMode = !isDesktopMode
                desktopBtn.text = if (isDesktopMode) "Desktop: ON" else "Mobile: ON"
                applyViewportMode(webView, isDesktopMode)
                webView.reload()
            }

            lockToggleBtn = makeUtilBtn(
                if (autoLockOnMinimize) "Lock: ON" else "Lock: OFF",
                1.0f,
                dp(5)
            ) {
                autoLockOnMinimize = !autoLockOnMinimize
                vault.put("auto_lock", autoLockOnMinimize.toString())
                lockToggleBtn.text = if (autoLockOnMinimize) "Lock: ON" else "Lock: OFF"
                Toast.makeText(
                    this@MainActivity,
                    if (autoLockOnMinimize) "Auto-lock on minimize enabled" else "Auto-lock on minimize disabled",
                    Toast.LENGTH_SHORT
                ).show()
            }

            val topBtn = makeUtilBtn("Top", 0.75f, dp(5)) {
                webView.evaluateJavascript("window.scrollTo({top: 0, behavior: 'smooth'});", null)
            }

            val reloadBtn = makeUtilBtn("Reload", 0.85f, 0) {
                val locked = bindProcessToWifi(this@MainActivity)
                statusBadge.text = if (locked) "WI-FI LOCKED" else "OFFLINE"
                statusBadge.setTextColor(if (locked) Color.parseColor("#00E676") else Color.parseColor("#FF5252"))
                statusBadge.background = makeRoundRect(
                    if (locked) Color.parseColor("#133324") else Color.parseColor("#38161A"),
                    dp(4).toFloat()
                )
                applyViewportMode(webView, isDesktopMode)
                webView.reload()
            }

            utilRow.addView(backBtn)
            utilRow.addView(desktopBtn)
            utilRow.addView(lockToggleBtn)
            utilRow.addView(topBtn)
            utilRow.addView(reloadBtn)
            addView(utilRow)
        }
    }

    private fun highlightActiveTab(activeIndex: Int) {
        tabButtons.forEachIndexed { idx, btn ->
            if (idx == activeIndex) {
                btn.background = makeRoundRect(Color.parseColor("#2563EB"), dp(15).toFloat())
                btn.setTextColor(Color.WHITE)
            } else {
                btn.background = makeRoundRect(Color.parseColor("#1E2433"), dp(15).toFloat())
                btn.setTextColor(Color.parseColor("#CBD5E1"))
            }
        }
    }

    private fun navigateToRouterSection(tab: RouterTab) {
        if (tab.label == "Home") {
            webView.loadUrl("http://$gatewayIp")
            return
        }
        val kwJson = tab.keywords.joinToString(",") { "'$it'" }
        val js = """
            (function() {
                var kws = [$kwJson];
                function matches(txt) {
                    if (!txt) return false;
                    var lower = txt.toLowerCase().trim();
                    for (var i = 0; i < kws.length; i++) {
                        if (lower.indexOf(kws[i]) !== -1) return true;
                    }
                    return false;
                }
                function searchDoc(doc) {
                    var links = doc.querySelectorAll('a, button, li, span, td, div[onclick]');
                    for (var i = 0; i < links.length; i++) {
                        var el = links[i];
                        var t = el.innerText || el.textContent || el.getAttribute('href') || '';
                        if (t.length < 40 && matches(t)) {
                            el.click();
                            return true;
                        }
                    }
                    var frames = doc.querySelectorAll('iframe, frame');
                    for (var f = 0; f < frames.length; f++) {
                        try {
                            if (frames[f].contentDocument && searchDoc(frames[f].contentDocument)) {
                                return true;
                            }
                        } catch (e) {}
                    }
                    return false;
                }
                return searchDoc(document);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js) { res ->
            if (res == "false") {
                Toast.makeText(
                    this,
                    "Log in first or open '${tab.label}' from router menu",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun setHudVisible(visible: Boolean) {
        isHudVisible = visible
        val vis = if (visible) View.VISIBLE else View.GONE
        topBar.visibility = vis
        bottomDock.visibility = vis
        expandFab.visibility = if (visible) View.GONE else View.VISIBLE
    }

    private fun buildLockOverlay(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0B0E14"))
            setPadding(dp(24), dp(24), dp(24), dp(24))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            val title = TextView(this@MainActivity).apply {
                text = "Router Portal Locked"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
            }

            lockStatusText = TextView(this@MainActivity).apply {
                text = "Verify with Fingerprint, Face Unlock, PIN, Pattern, or Password"
                setTextColor(Color.parseColor("#9AA4B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = dp(8)
                lp.bottomMargin = dp(20)
                layoutParams = lp
            }

            unlockActionBtn = makeCompactBtn("Unlock Portal", "#2563EB", "#FFFFFF", 0) {
                promptUnlock()
            }

            addView(title)
            addView(lockStatusText)
            addView(unlockActionBtn)
        }
    }

    private fun isDeviceCredentialSecure(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isDeviceSecure == true
    }

    private fun promptUnlock() {
        if (isUnlocked) {
            onUnlocked()
            return
        }
        if (isAuthInProgress) return

        // Fail-Closed Security Policy: Never bypass lock screen if device security is disabled
        if (!isDeviceCredentialSecure()) {
            lockStatusText.text =
                "Security Lock Required: Set a device PIN, Pattern, Password, Fingerprint, or Face Unlock in Android Settings to access the encrypted vault."
            unlockActionBtn.text = "Open Security Settings"
            unlockActionBtn.setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                } catch (_: Exception) {
                    Toast.makeText(this, "Enable a screen lock in device Settings", Toast.LENGTH_LONG).show()
                }
            }
            return
        }

        lockStatusText.text = "Verify with Fingerprint, Face Unlock, PIN, Pattern, or Password"
        unlockActionBtn.text = "Unlock Portal"
        unlockActionBtn.setOnClickListener { promptUnlock() }

        val bm = getSystemService(Context.BIOMETRIC_SERVICE) as? BiometricManager
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

        val canBiometric = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            bm?.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            true
        }

        if (!canBiometric) {
            lockStatusText.text = "Biometric/Credential authentication unavailable on this device."
            return
        }

        isAuthInProgress = true
        val builder = BiometricPrompt.Builder(this)
            .setTitle("Unlock Router Portal")
            .setSubtitle("Use Fingerprint, Face Unlock, PIN, Pattern, or Password")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(authenticators)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }

        val prompt = builder.build()
        prompt.authenticate(
            CancellationSignal(),
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    isAuthInProgress = false
                    isUnlocked = true
                    isFirstUnlockDone = true
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    isAuthInProgress = false
                }

                override fun onAuthenticationFailed() {
                    // Prompt stays active for retry
                }
            }
        )
    }

    private fun onUnlocked() {
        lockOverlay.visibility = View.GONE
        webView.settings.blockNetworkLoads = false
        webView.onResume()
        webView.resumeTimers()
        if (webView.url.isNullOrBlank()) {
            webView.loadUrl(currentUrl)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isUnlocked && !isAuthInProgress) {
            promptUnlock()
        }
    }

    override fun onStop() {
        super.onStop()
        if (autoLockOnMinimize || !isFirstUnlockDone) {
            isUnlocked = false
            lockOverlay.visibility = View.VISIBLE
            if (::webView.isInitialized) {
                webView.stopLoading()
                webView.settings.blockNetworkLoads = true
                webView.onPause()
                webView.pauseTimers()
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView(): WebView {
        return WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false

            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

            applyViewportMode(this, isDesktopMode)

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (newProgress in 1..99) {
                        progressBar.visibility = View.VISIBLE
                        progressBar.progress = newProgress
                    } else {
                        progressBar.visibility = View.GONE
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return true
                    val scheme = uri.scheme?.lowercase() ?: return true
                    val host = uri.host ?: return true

                    if ((scheme == "http" || scheme == "https") &&
                        host == gatewayIp &&
                        isPrivateLanIp(host)
                    ) {
                        return false
                    }

                    Toast.makeText(
                        this@MainActivity,
                        "Blocked external navigation: $host",
                        Toast.LENGTH_SHORT
                    ).show()
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    hadSelfSignedSslError = false
                    super.onPageStarted(view, url, favicon)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    applyViewportMode(view, isDesktopMode)
                    if (url != null) {
                        currentUrl = url
                        urlText.text = url
                    }
                }

                @SuppressLint("WebViewClientOnReceivedSslError")
                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    val failingHost = Uri.parse(error?.url ?: "").host ?: ""
                    if (failingHost == gatewayIp && isPrivateLanIp(failingHost)) {
                        hadSelfSignedSslError = true
                        handler?.proceed()
                    } else {
                        handler?.cancel()
                    }
                }
            }
        }
    }

    private fun applyViewportMode(wv: WebView?, isDesktop: Boolean) {
        wv ?: return
        if (isDesktop) {
            wv.settings.userAgentString =
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            wv.settings.useWideViewPort = true
            wv.settings.loadWithOverviewMode = true
            wv.setInitialScale(42)

            val jsDesktop = """
                (function() {
                    var meta = document.querySelector('meta[name="viewport"]');
                    if (!meta) {
                        meta = document.createElement('meta');
                        meta.name = 'viewport';
                        document.head.appendChild(meta);
                    }
                    meta.content = 'width=1150, initial-scale=0.38, user-scalable=yes';
                })();
            """.trimIndent()
            wv.evaluateJavascript(jsDesktop, null)
        } else {
            wv.settings.userAgentString = null
            wv.settings.useWideViewPort = false
            wv.settings.loadWithOverviewMode = false
            wv.setInitialScale(0)

            val jsMobile = """
                (function() {
                    var meta = document.querySelector('meta[name="viewport"]');
                    if (meta) {
                        meta.content = 'width=device-width, initial-scale=1.0, user-scalable=yes';
                    }
                })();
            """.trimIndent()
            wv.evaluateJavascript(jsMobile, null)
        }
    }

    private fun showCredentialsDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }

        val userInput = EditText(this).apply {
            hint = "Username (e.g. admin)"
            setText(vault.get("user") ?: "admin")
            isSingleLine = true
        }

        val passInput = EditText(this).apply {
            hint = "Router Password"
            setText(vault.get("pass") ?: "")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }

        val ipInput = EditText(this).apply {
            hint = "Gateway IP (e.g. 192.168.1.1)"
            setText(gatewayIp)
            isSingleLine = true
        }

        box.addView(userInput)
        box.addView(passInput)
        box.addView(ipInput)

        AlertDialog.Builder(this)
            .setTitle("Encrypted Router Vault")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val newUser = userInput.text.toString().trim()
                val newPass = passInput.text.toString()
                val newIp = ipInput.text.toString().trim()
                    .removePrefix("http://")
                    .removePrefix("https://")
                    .trimEnd('/')

                if (newIp.isNotEmpty() && !isPrivateLanIp(newIp)) {
                    Toast.makeText(
                        this,
                        "Invalid IP: Must be a private LAN IPv4 (192.168.x.x / 10.x.x.x)",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setPositiveButton
                }

                vault.put("user", newUser)
                vault.put("pass", newPass)
                if (newIp.isNotEmpty()) {
                    vault.put("gateway_ip", newIp)
                }

                if (newIp.isNotEmpty() && newIp != gatewayIp) {
                    gatewayIp = newIp
                    currentUrl = "http://$newIp"
                    urlText.text = currentUrl
                    webView.loadUrl(currentUrl)
                }
                Toast.makeText(this, "Encrypted & Saved!", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Reset Trust") { _, _ ->
                vault.remove("pinned_router_fp_$gatewayIp")
                Toast.makeText(this, "Router trust pin cleared", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun registerModernBackNavigation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) {
                if (::webView.isInitialized && webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            if (::webView.isInitialized && webView.canGoBack()) {
                webView.goBack()
            } else {
                @Suppress("DEPRECATION")
                super.onBackPressed()
            }
        }
    }

    override fun onDestroy() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.bindProcessToNetwork(null)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun isPrivateLanIp(host: String): Boolean {
        val parts = host.split(".")
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        return when {
            nums[0] == 10 -> true
            nums[0] == 172 && nums[1] in 16..31 -> true
            nums[0] == 192 && nums[1] == 168 -> true
            else -> false
        }
    }

    private fun bindProcessToWifi(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            @Suppress("DEPRECATION")
            val wifiNetwork = cm.allNetworks.firstOrNull { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            if (wifiNetwork != null) {
                cm.bindProcessToNetwork(wifiNetwork)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun detectRouterGatewayIp(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            @Suppress("DEPRECATION")
            val wifiNet = cm.allNetworks.firstOrNull { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: return null

            val linkProps: LinkProperties = cm.getLinkProperties(wifiNet) ?: return null
            val gateway = linkProps.routes
                .firstOrNull { it.isDefaultRoute && it.gateway != null }
                ?.gateway
                ?.hostAddress

            if (!gateway.isNullOrBlank() && isPrivateLanIp(gateway)) gateway else "192.168.1.1"
        } catch (_: Exception) {
            null
        }
    }

    private fun makeCompactBtn(
        label: String,
        bgHex: String,
        textHex: String,
        rightMarginPx: Int,
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(null, Typeface.BOLD)
            background = makeRoundRect(Color.parseColor(bgHex), dp(6).toFloat())
            setPadding(dp(9), dp(4), dp(9), dp(4))
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(30)
            )
            lp.rightMargin = rightMarginPx
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun makeUtilBtn(
        label: String,
        weight: Float,
        rightMarginPx: Int,
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(null, Typeface.BOLD)
            background = makeRoundRect(Color.parseColor("#1E2433"), dp(6).toFloat())
            setPadding(dp(4), dp(4), dp(4), dp(4))
            minHeight = 0
            minimumHeight = 0
            val lp = LinearLayout.LayoutParams(0, dp(32), weight)
            lp.rightMargin = rightMarginPx
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun makeRoundRect(colorInt: Int, radiusPx: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(colorInt)
            cornerRadius = radiusPx
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private class SecureVault(context: Context) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences(PREFS_SECURE, Context.MODE_PRIVATE)

        private fun getOrCreateKey(): SecretKey {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
            )
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGen.init(spec)
            return keyGen.generateKey()
        }

        fun put(key: String, value: String) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            prefs.edit().putString(key, Base64.encodeToString(combined, Base64.NO_WRAP)).apply()
        }

        fun get(key: String): String? {
            val encoded = prefs.getString(key, null) ?: return null
            return try {
                val combined = Base64.decode(encoded, Base64.NO_WRAP)
                if (combined.size < 13) return null
                val iv = combined.copyOfRange(0, 12)
                val ciphertext = combined.copyOfRange(12, combined.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
            } catch (_: Exception) {
                null
            }
        }

        fun remove(key: String) {
            prefs.edit().remove(key).apply()
        }

        fun migrateLegacyIfNeeded(context: Context) {
            val legacy = context.getSharedPreferences(PREFS_LEGACY, Context.MODE_PRIVATE)
            if (legacy.contains("user") || legacy.contains("pass")) {
                legacy.getString("user", null)?.let { put("user", it) }
                legacy.getString("pass", null)?.let { put("pass", it) }
                legacy.edit().clear().apply()
            }
            val oldVault = context.getSharedPreferences(PREFS_OLD_VAULT, Context.MODE_PRIVATE)
            if (oldVault.all.isNotEmpty()) {
                oldVault.edit().clear().apply()
            }
        }
    }
}
