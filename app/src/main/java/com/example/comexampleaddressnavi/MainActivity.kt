package com.example.comexampleaddressnavi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.util.Size
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 他アプリから「共有」または「テキスト選択メニュー」で住所を受け取った場合
        val shared = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else -> null
        }
        setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Ink)) {
                    AppRoot(lifecycleOwner = this@MainActivity, sharedText = shared)
                }
            }
        }
    }
}

private enum class Screen { Menu, Single, Multi, MultiPlan, History }

@Composable
private fun AppRoot(lifecycleOwner: LifecycleOwner, sharedText: String?) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> granted = result[Manifest.permission.CAMERA] == true }

    // 住所辞書は約1.4MB。UIを止めないよう裏で展開する。
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { AddressDictionary.load(context) }
    }

    // 共有で受け取ったテキストは既に文字データなので、カメラもOCRも通さない
    if (sharedText != null) {
        SharedTextScreen(sharedText)
        return
    }

    var screen by remember { mutableStateOf(Screen.Menu) }
    var history by remember { mutableStateOf(HistoryStore.list(context)) }
    // まとめて配達で溜めた届け先。画面を移っても保持したいのでここに置く。
    var stops by remember { mutableStateOf<List<Stop>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var mode by remember { mutableStateOf(TravelMode.DRIVING) }
    var avoidHighways by remember { mutableStateOf(Settings.avoidHighways(context)) }

    fun refreshHistory() { history = HistoryStore.list(context) }

    when (screen) {
        Screen.Menu -> MenuScreen(
            stopCount = stops.size,
            historyCount = history.size,
            avoidHighways = avoidHighways,
            onAvoidHighwaysChange = {
                Settings.setAvoidHighways(context, it)
                avoidHighways = it
            },
            onSingle = { if (granted) screen = Screen.Single else launcher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_COARSE_LOCATION)
            ) },
            onMulti = { if (granted) screen = if (stops.isEmpty()) Screen.Multi else Screen.MultiPlan
                        else launcher.launch(
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_COARSE_LOCATION)
                        ) },
            onHistory = { screen = Screen.History }
        )

        Screen.Single -> if (granted) {
            CaptureScreen(
                lifecycleOwner = lifecycleOwner,
                onBack = { screen = Screen.Menu },
                onRecorded = { refreshHistory() }
            )
        } else {
            PermissionPrompt(onRequest = {
                launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_COARSE_LOCATION))
            })
        }

        Screen.Multi -> if (granted) {
            CaptureScreen(
                lifecycleOwner = lifecycleOwner,
                multiMode = true,
                stopCount = stops.size,
                onAddStop = { stop ->
                    stops = stops + stop
                    screen = Screen.MultiPlan
                },
                onOpenPlan = { screen = Screen.MultiPlan },
                onBack = { screen = if (stops.isEmpty()) Screen.Menu else Screen.MultiPlan },
                onRecorded = { refreshHistory() }
            )
        } else {
            PermissionPrompt(onRequest = {
                launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_COARSE_LOCATION))
            })
        }

        Screen.MultiPlan -> MultiPlanScreen(
            stops = stops,
            here = lastKnownLocation(context),
            selected = selected,
            onToggle = { i ->
                selected = if (selected.contains(i)) selected - i else selected + i
            },
            onRemove = { i ->
                stops = stops.filterIndexed { idx, _ -> idx != i }
                selected = emptySet()
            },
            onAddMore = { screen = Screen.Multi },
            onGo = {
                val here = lastKnownLocation(context)
                // 現在地に近い順に並べて経由地にする。Googleマップ側では並べ替えられない。
                val ordered = selected.sortedBy { i ->
                    val p = stops.getOrNull(i)?.point()
                    if (p == null || here == null) Double.MAX_VALUE else distanceKm(here, p)
                }.mapNotNull { stops.getOrNull(it) }
                ordered.forEach { HistoryStore.record(context, it.address) }
                refreshHistory()
                MapsLauncher.showRouteWithWaypoints(
                    context,
                    ordered.map { s ->
                        val p = s.point()
                        if (p != null) "${p[0]},${p[1]}" else s.address
                    },
                    mode
                )
                // 回った分はリストから外す
                stops = stops.filterIndexed { idx, _ -> !selected.contains(idx) }
                selected = emptySet()
            },
            onBack = { screen = Screen.Menu }
        )

        Screen.History -> HistoryScreen(
            entries = history,
            onPick = { address ->
                MapsLauncher.showRoute(context, address, mode)
                HistoryStore.record(context, address)
                refreshHistory()
            },
            onDelete = { address ->
                HistoryStore.remove(context, address)
                refreshHistory()
            },
            onBack = { screen = Screen.Menu }
        )
    }
}

@Composable
private fun PermissionPrompt(onRequest: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "住所ナビ",
            color = Paper, fontSize = 26.sp, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "伝票の住所を写すと、Googleマップで経路を開きます。",
            color = Paper.copy(alpha = 0.8f), fontSize = 15.sp,
            lineHeight = 22.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "撮影した画像は端末の中だけで処理され、どこにも送信されません。",
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onRequest,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SignBlue, contentColor = Color.White)
        ) { Text("カメラを許可", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun CaptureScreen(
    lifecycleOwner: LifecycleOwner,
    multiMode: Boolean = false,
    stopCount: Int = 0,
    onAddStop: (Stop) -> Unit = {},
    onOpenPlan: () -> Unit = {},
    onBack: () -> Unit = {},
    onRecorded: () -> Unit = {}
) {
    val context = LocalContext.current

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            // 50MPそのままだとBitmap化でメモリを使いすぎるため12MP前後を狙う
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(4032, 3024),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
            )
            .build()
    }
    val recognizer = remember {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var previewRef by remember { mutableStateOf<PreviewView?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTick by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val maxZoom = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f

    var busy by remember { mutableStateOf(false) }
    var candidates by remember { mutableStateOf<List<Candidate>>(emptyList()) }
    var rawLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var chosen by remember { mutableStateOf("") }
    var showSheet by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(TravelMode.DRIVING) }
    var dictMatch by remember { mutableStateOf<AddressDictionary.Match?>(null) }
    var trace by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var pinnedPref by remember { mutableStateOf(AreaStore.prefecture(context)) }
    var pinnedCity by remember { mutableStateOf(AreaStore.city(context)) }
    var showAreaPicker by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(HistoryStore.list(context)) }
    val historyKeys = remember(history) { history.map { HistoryStore.key(it.address) }.toHashSet() }
    // 県だけの固定も「固定済み」として扱う
    val areaPinned = pinnedPref != null
    val scope = rememberCoroutineScope()

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        try {
            recognizer.process(InputImage.fromFilePath(context, uri))
                .addOnSuccessListener { result ->
                    val lines = result.textBlocks.flatMap { it.lines }.map { it.text }
                    rawLines = lines
                    val r = buildCandidates(lines, pinnedPref, pinnedCity, lastKnownLocation(context), historyKeys)
                    candidates = r.first
                    dictMatch = r.second
                    trace = r.third
                    chosen = candidates.firstOrNull()?.text ?: ""
                    val slip = SlipParser.parse(lines)
                    val past = HistoryStore.lookup(context, chosen)
                    phone = slip.phone ?: past?.phone ?: ""
                    note = slip.note ?: past?.note ?: ""
                    showSheet = true
                }
                .addOnCompleteListener { busy = false }
        } catch (_: Exception) {
            busy = false
        }
    }

    fun takeShot() {
        busy = true
        imageCapture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(proxy: ImageProxy) {
                    val cropped = try {
                        cropToGuide(proxy.toBitmap(), proxy.imageInfo.rotationDegrees)
                    } catch (_: Exception) {
                        proxy.close(); busy = false; return
                    }
                    // 住所は枠内だけを読む（余計な文字を除くと精度が上がる）
                    // 電話番号と配達指示は伝票の別の場所にあるので、全体からも読む
                    val whole = try {
                        uprightBitmap(proxy.toBitmap(), proxy.imageInfo.rotationDegrees)
                    } catch (_: Exception) { null }

                    recognizer.process(InputImage.fromBitmap(cropped, 0))
                        .addOnSuccessListener { result ->
                            val lines = result.textBlocks.flatMap { it.lines }.map { it.text }
                            rawLines = lines
                            val r = buildCandidates(lines, pinnedPref, pinnedCity, lastKnownLocation(context), historyKeys)
                            candidates = r.first
                            dictMatch = r.second
                            trace = r.third
                            chosen = candidates.firstOrNull()?.text ?: ""

                            fun finish(slipLines: List<String>) {
                                val slip = SlipParser.parse(slipLines)
                                val past = HistoryStore.lookup(context, chosen)
                                phone = slip.phone ?: past?.phone ?: ""
                                note = slip.note ?: past?.note ?: ""
                                showSheet = true
                                busy = false
                            }

                            if (whole == null) finish(lines)
                            else recognizer.process(InputImage.fromBitmap(whole, 0))
                                .addOnSuccessListener { full ->
                                    finish(full.textBlocks.flatMap { it.lines }.map { it.text })
                                }
                                .addOnFailureListener { finish(lines) }
                        }
                        .addOnFailureListener { busy = false }
                        .addOnCompleteListener { proxy.close() }
                }

                override fun onError(exception: ImageCaptureException) {
                    busy = false
                }
            }
        )
    }

    /** 枠の中心にピントを合わせ、合焦を待ってから撮る */
    fun capture() {
        if (busy) return
        busy = true
        val view = previewRef
        if (view == null) {
            takeShot(); return
        }
        try {
            val point = view.meteringPointFactory.createPoint(view.width / 2f, view.height / 2f)
            val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build()
            val future = camera?.cameraControl?.startFocusAndMetering(action)
            if (future == null) {
                takeShot(); return
            }
            future.addListener({ takeShot() }, ContextCompat.getMainExecutor(context))
        } catch (_: Exception) {
            takeShot()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f).align(Alignment.Center),
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                // 画面の枠と実際に切り出す範囲をずらさないため、全体を収めて表示する
                previewView.scaleType = PreviewView.ScaleType.FIT_CENTER
                previewRef = previewView
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    val provider = future.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    provider.unbindAll()
                    camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                    )
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )

        // 枠の外を暗く落として、読ませたい帯だけを明るく残す。
        // 縦長の端末ではプレビュー上下に黒帯が出るが、この暗幕と地続きに見えるので余白が気にならない。
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .align(Alignment.Center)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        focusPoint = offset
                        focusTick++
                        val view = previewRef ?: return@detectTapGestures
                        try {
                            val point = view.meteringPointFactory.createPoint(offset.x, offset.y)
                            camera?.cameraControl?.startFocusAndMetering(
                                FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                    .setAutoCancelDuration(5, TimeUnit.SECONDS)
                                    .build()
                            )
                        } catch (_: Exception) {
                            // 合焦できない端末では何もしない
                        }
                    }
                }
        ) {
            val scrim = Color.Black.copy(alpha = 0.62f)
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().weight((1f - GUIDE_HEIGHT_RATIO) / 2f).background(scrim))
                Box(Modifier.fillMaxWidth().weight(GUIDE_HEIGHT_RATIO)) {
                    GuideBrackets(Modifier.fillMaxSize())
                }
                Box(Modifier.fillMaxWidth().weight((1f - GUIDE_HEIGHT_RATIO) / 2f).background(scrim)) {
                    Text(
                        "20cm離してズームで寄る",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
                    )
                }
            }

            // ピント合わせのタップ位置に短く印を出す
            focusPoint?.let { pt ->
                FocusRing(pt)
            }
        }

        LaunchedEffect(focusTick) {
            if (focusTick > 0) {
                delay(900)
                focusPoint = null
            }
        }

        OverlayChip(
            text = when {
                pinnedCity != null -> "エリア: $pinnedCity"
                pinnedPref != null -> "エリア: $pinnedPref"
                else -> "エリア: 自動"
            },
            active = areaPinned,
            onClick = { showAreaPicker = true },
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 14.dp, top = 14.dp)
        )

        if (multiMode) {
            OverlayChip(
                text = if (stopCount > 0) "リスト $stopCount 件" else "リスト",
                active = stopCount > 0,
                onClick = onOpenPlan,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(end = 14.dp, top = 14.dp)
            )
        } else if (history.isNotEmpty()) {
            OverlayChip(
                text = "履歴",
                active = false,
                onClick = { showHistory = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(end = 14.dp, top = 14.dp)
            )
        }

        // 戻る導線。メニューに帰れないと詰まる。
        OverlayChip(
            text = "◀",
            active = false,
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 14.dp, top = 62.dp)
        )

        if (showHistory) {
            HistoryDialog(
                entries = history,
                onDismiss = { showHistory = false },
                onPick = { address ->
                    candidates = listOf(Candidate(address, "履歴"))
                    rawLines = emptyList()
                    dictMatch = null
                    trace = ""
                    chosen = address
                    showHistory = false
                    showSheet = true
                },
                onDelete = { address ->
                    HistoryStore.remove(context, address)
                    history = HistoryStore.list(context)
                },
                onClear = {
                    HistoryStore.clear(context)
                    history = emptyList()
                    showHistory = false
                }
            )
        }

        if (showAreaPicker) {
            AreaPickerDialog(
                current = pinnedPref,
                onDismiss = { showAreaPicker = false },
                onPick = { pref, city ->
                    AreaStore.save(context, pref, city)
                    pinnedPref = pref
                    pinnedCity = city
                    showAreaPicker = false
                }
            )
        }

        if (!showSheet) {
            // 倍率は段階式にする。走行前に片手で押すので、滑らせて合わせるより速い。
            if (maxZoom > 1f) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 122.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1f, 2f, 3f, 5f).filter { it <= maxZoom }.forEach { z ->
                        ZoomChip(
                            label = if (z == 1f) "1×" else "${z.toInt()}×",
                            active = kotlin.math.abs(zoom - z) < 0.05f
                        ) {
                            zoom = z
                            camera?.cameraControl?.setZoomRatio(z)
                        }
                    }
                }
            }

            // 下段は 画像から / 読取 / ライト の三点で釣り合いを取る
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp)
            ) {
                OverlayChip(
                    text = "画像から",
                    active = false,
                    onClick = {
                        pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.align(Alignment.CenterStart)
                )

                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(76.dp)
                        .background(Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(5.dp)
                        .background(if (busy) Color.White.copy(alpha = 0.5f) else Color.White, CircleShape)
                        .clickable(enabled = !busy) { capture() },
                    contentAlignment = Alignment.Center
                ) {
                    if (busy) CircularProgressIndicator(color = SignBlue, strokeWidth = 3.dp)
                    else Text("読取", color = SignBlue, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                OverlayChip(
                    text = "ライト",
                    active = torchOn,
                    onClick = {
                        torchOn = !torchOn
                        camera?.cameraControl?.enableTorch(torchOn)
                    },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }

        if (showSheet) {
            ResultSheet(
                candidates = candidates,
                rawLines = rawLines,
                chosen = chosen,
                onChosenChange = { chosen = it },
                mode = mode,
                onModeChange = { mode = it },
                onRetake = { showSheet = false },
                phone = phone,
                onPhoneChange = { phone = it },
                note = note,
                onNoteChange = { note = it },
                onCall = {
                    val digits = phone.filter { c -> c.isDigit() }
                    if (digits.isNotEmpty()) {
                        context.startActivity(
                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
                        )
                    }
                },
                multiMode = multiMode,
                onAddStop = {
                    val m = dictMatch
                    onAddStop(Stop(chosen, m?.lat, m?.lon))
                },
                onShowRoute = {
                    HistoryStore.record(context, chosen, phone.takeIf { it.isNotBlank() }, note)
                    history = HistoryStore.list(context); onRecorded()
                    MapsLauncher.showRoute(context, chosen, mode)
                },
                onNavigate = {
                    HistoryStore.record(context, chosen, phone.takeIf { it.isNotBlank() }, note)
                    history = HistoryStore.list(context); onRecorded()
                    MapsLauncher.startNavigation(context, chosen, mode)
                },
                onOpenByPoint = {
                    HistoryStore.record(context, chosen, phone.takeIf { it.isNotBlank() }, note)
                    history = HistoryStore.list(context); onRecorded()
                    scope.launch {
                        Toast.makeText(context, "座標を問い合わせ中…", Toast.LENGTH_SHORT).show()
                        val hit = withContext(Dispatchers.IO) { Geocoder.geocode(chosen) }
                        val m = dictMatch
                        when {
                            hit != null -> {
                                Toast.makeText(
                                    context,
                                    "${hit.source}: %.5f, %.5f".format(hit.lat, hit.lon),
                                    Toast.LENGTH_LONG
                                ).show()
                                MapsLauncher.showRouteToPoint(context, hit.lat, hit.lon, chosen, mode)
                            }
                            m != null -> {
                                Toast.makeText(
                                    context,
                                    "オンライン取得できず → 辞書の丁目座標: %.5f, %.5f".format(m.lat, m.lon),
                                    Toast.LENGTH_LONG
                                ).show()
                                MapsLauncher.showRouteToPoint(context, m.lat, m.lon, chosen, mode)
                            }
                            else -> {
                                Toast.makeText(context, "座標を取得できず、住所のまま開きます", Toast.LENGTH_LONG).show()
                                MapsLauncher.showRoute(context, chosen, mode)
                            }
                        }
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
                trace = trace
            )
        }
    }
}

/** 住所候補に、数字だけで構成された郵便番号候補を足す。感熱紙では漢字より数字のほうが残る */
/** 候補と、それがどこから来たか。出所が見えると採用の判断がしやすい。 */
class Candidate(val text: String, val source: String, val seen: Boolean = false)

private fun buildCandidates(
    lines: List<String>,
    pinnedPref: String?,
    pinnedCity: String?,
    here: DoubleArray?,
    historyKeys: Set<String>
): Triple<List<Candidate>, AddressDictionary.Match?, String> {
    val text = lines.joinToString("")

    // 信頼できる順に市区町村を決める。
    // 市まで固定 > 県だけ固定して市は推定 > テキストから両方読む > 現在地から最寄り。
    val key = when {
        pinnedPref != null && pinnedCity != null -> pinnedPref + pinnedCity
        pinnedPref != null ->
            AddressDictionary.findCityInPrefecture(text, pinnedPref)?.let { pinnedPref + it }
                ?: here?.let { AddressDictionary.nearestCityKey(it, pinnedPref) }
        else ->
            AddressDictionary.guessCityKey(text)
                ?: here?.let { AddressDictionary.nearestCityKey(it) }
    }

    val matches = if (key == null) emptyList() else AddressDictionary.findInArea(text, key)

    val list = ArrayList<Candidate>()
    // 実在する町名の候補を上に並べる。存在しない読み取り結果は下に残して比較できるようにする。
    matches.forEach { list.add(Candidate(it.address, "辞書")) }
    AddressExtractor.extract(lines).forEach { list.add(Candidate(it, "読取")) }
    AddressExtractor.postalCandidate(lines)?.let { list.add(Candidate(it, "郵便番号")) }

    val trace = buildString {
        if (AddressDictionary.isReady) append("辞書OK(${AddressDictionary.cityCount}市) ")
        else append("辞書NG[" + AddressDictionary.loadError + "] ")
        append("エリア=")
        append(key ?: "未確定")
        append(" / ")
        append(AddressDictionary.lastTrace)
    }
    // 過去に実際へ向かった住所と一致する候補には印を付ける。
    // 集合をあらかじめ作ってあるので、履歴が何件あっても速度は変わらない。
    val dedupe = HashSet<String>()
    val unique = list
        .filter { it.text.isNotBlank() && dedupe.add(it.text) }
        .map {
            if (historyKeys.contains(HistoryStore.key(it.text))) {
                Candidate(it.text, it.source, seen = true)
            } else it
        }
    return Triple(unique, matches.firstOrNull(), trace)
}

/** 直近に取得済みの位置。測位は行わないので電池もほぼ使わない。 */
private fun lastKnownLocation(context: Context): DoubleArray? = try {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val best: Location? = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    best?.let { doubleArrayOf(it.latitude, it.longitude) }
} catch (_: SecurityException) {
    null
}

@Composable
private fun SharedTextScreen(text: String) {
    var chosen by remember { mutableStateOf(text.trim()) }
    var mode by remember { mutableStateOf(TravelMode.DRIVING) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize().background(Ink)) {
        Text(
            "共有されたテキストを読み込みました",
            color = Muted,
            fontSize = 13.sp,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(24.dp)
        )
        ResultSheet(
            candidates = listOf(Candidate(text.trim(), "共有")),
            rawLines = listOf(text),
            chosen = chosen,
            onChosenChange = { chosen = it },
            mode = mode,
            onModeChange = { mode = it },
            onRetake = { },
            onShowRoute = {
                HistoryStore.record(context, chosen)
                MapsLauncher.showRoute(context, chosen, mode)
            },
            onNavigate = {
                HistoryStore.record(context, chosen)
                MapsLauncher.startNavigation(context, chosen, mode)
            },
            onOpenByPoint = {
                HistoryStore.record(context, chosen)
                scope.launch {
                    val hit = withContext(Dispatchers.IO) { Geocoder.geocode(chosen) }
                    if (hit != null) {
                        Toast.makeText(context, "${hit.source}: %.5f, %.5f".format(hit.lat, hit.lon), Toast.LENGTH_LONG).show()
                        MapsLauncher.showRouteToPoint(context, hit.lat, hit.lon, chosen, mode)
                    } else {
                        Toast.makeText(context, "座標を取得できず、住所のまま開きます", Toast.LENGTH_LONG).show()
                        MapsLauncher.showRoute(context, chosen, mode)
                    }
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter),
            showRetake = false
        )
    }
}

/** 画面中央の帯だけをOCRに渡す。周囲の宛名や品目を除くと誤読が大きく減る */
private const val GUIDE_HEIGHT_RATIO = 0.30f

/** 撮影画像を正しい向きに直す。全体を読むときにも使う。 */
private fun uprightBitmap(source: Bitmap, rotationDegrees: Int): Bitmap =
    if (rotationDegrees == 0) source else Bitmap.createBitmap(
        source, 0, 0, source.width, source.height,
        Matrix().apply { postRotate(rotationDegrees.toFloat()) }, true
    )

private fun cropToGuide(source: Bitmap, rotationDegrees: Int): Bitmap {
    val upright = uprightBitmap(source, rotationDegrees)
    val bandHeight = (upright.height * GUIDE_HEIGHT_RATIO).toInt().coerceAtLeast(1)
    val top = ((upright.height - bandHeight) / 2).coerceAtLeast(0)
    return Bitmap.createBitmap(upright, 0, top, upright.width, bandHeight)
}

@Composable
private fun ResultSheet(
    candidates: List<Candidate>,
    rawLines: List<String>,
    chosen: String,
    onChosenChange: (String) -> Unit,
    mode: TravelMode,
    onModeChange: (TravelMode) -> Unit,
    onRetake: () -> Unit,
    onShowRoute: () -> Unit,
    onNavigate: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenByPoint: (() -> Unit)? = null,
    showRetake: Boolean = true,
    trace: String = "",
    phone: String = "",
    onPhoneChange: (String) -> Unit = {},
    note: String = "",
    onNoteChange: (String) -> Unit = {},
    onCall: () -> Unit = {},
    multiMode: Boolean = false,
    onAddStop: () -> Unit = {}
) {
    var showDetail by remember { mutableStateOf(false) }
    var noteOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Sheet,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 16.dp
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 16.dp)
        ) {
            // つまみ。下から出るシートであることを形で示す。
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 16.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(2.dp))
            )

            if (candidates.isEmpty()) {
                SectionLabel("読み取れませんでした")
                Spacer(Modifier.height(6.dp))
                Text(
                    if (rawLines.isEmpty()) "文字が写っていません。もう少し近づいて撮り直してください。"
                    else "住所らしい部分が見つかりませんでした。枠に住所の行だけを入れてみてください。",
                    color = Muted, fontSize = 13.sp, lineHeight = 19.sp
                )
                Spacer(Modifier.height(16.dp))
            } else {
                SectionLabel("候補")
                Spacer(Modifier.height(8.dp))
                candidates.take(4).forEach { c ->
                    CandidateRow(
                        candidate = c,
                        selected = c.text == chosen,
                        onClick = { onChosenChange(c.text) }
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(14.dp))
            }

            SectionLabel("目的地")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = chosen,
                onValueChange = onChosenChange,
                singleLine = false,
                textStyle = LocalTextStyle.current.copy(fontSize = 17.sp),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Paper,
                    unfocusedTextColor = Paper,
                    focusedBorderColor = SignBlue,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                    cursorColor = SignBlue,
                    focusedContainerColor = Color.White.copy(alpha = 0.04f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.04f)
                )
            )

            Spacer(Modifier.height(10.dp))
            SectionLabel("電話")
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = onPhoneChange,
                    singleLine = true,
                    placeholder = { Text("読み取れなければ入力", color = Muted, fontSize = 14.sp) },
                    textStyle = LocalTextStyle.current.copy(fontSize = 16.sp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Paper,
                        unfocusedTextColor = Paper,
                        focusedBorderColor = SignBlue,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        cursorColor = SignBlue
                    )
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .background(
                            if (phone.isBlank()) Color.White.copy(alpha = 0.08f) else Amber,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable(enabled = phone.isNotBlank(), onClick = onCall)
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text(
                        "発信",
                        color = if (phone.isBlank()) Muted else Ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // メモは伝票にある場合とない場合があるので、空なら畳んでおく。
            Spacer(Modifier.height(10.dp))
            if (note.isBlank() && !noteOpen) {
                Box(
                    Modifier
                        .clickable { noteOpen = true }
                        .padding(vertical = 6.dp)
                ) {
                    Text("＋ メモを追加", color = Muted, fontSize = 13.sp)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("メモ")
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier
                            .clickable {
                                onNoteChange("")
                                noteOpen = false
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text("メモなし", color = Muted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChange,
                    singleLine = false,
                    placeholder = {
                        Text("駐輪場所・呼び出し方など", color = Muted, fontSize = 13.sp)
                    },
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Amber,
                        unfocusedTextColor = Amber,
                        focusedBorderColor = Amber.copy(alpha = 0.6f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        cursorColor = Amber
                    )
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TravelMode.entries.forEach { m ->
                    ModeChip(m.label, m == mode) { onModeChange(m) }
                }
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = if (multiMode) onAddStop else onShowRoute,
                enabled = chosen.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (multiMode) Amber else SignBlue,
                    contentColor = if (multiMode) Ink else Color.White,
                    disabledContainerColor = Color.White.copy(alpha = 0.08f)
                )
            ) {
                Text(
                    if (multiMode) "リストに追加" else "ルートを表示",
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                )
            }

            if (!multiMode) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onOpenByPoint != null) {
                        SecondaryButton("座標で開く", Modifier.weight(1f), onOpenByPoint)
                    }
                    SecondaryButton("ナビ開始", Modifier.weight(1f), onNavigate)
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showRetake) {
                    TextButton(onClick = onRetake) {
                        Text("撮り直す", color = Muted, fontSize = 13.sp)
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                if (trace.isNotEmpty()) {
                    TextButton(onClick = { showDetail = !showDetail }) {
                        Text(if (showDetail) "詳細を隠す" else "詳細", color = Muted, fontSize = 13.sp)
                    }
                }
            }

            if (showDetail && trace.isNotEmpty()) {
                Text(
                    trace,
                    color = if (trace.startsWith("辞書OK")) Muted else Danger,
                    fontSize = 11.sp, lineHeight = 15.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "認識: " + rawLines.joinToString(" / ").take(200),
                    color = Muted, fontSize = 11.sp, lineHeight = 15.sp
                )
            }
        }
    }
}

/**
 * ガイド枠。全周を線で囲うと重いので四隅だけにする。
 * アプリのアイコンと同じ形にして、何をする画面かを想起させる。
 */
@Composable
private fun GuideBrackets(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val arm = size.minDimension * 0.28f
        val w = 3.dp.toPx()
        val c = Color.White
        fun bracket(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(c, Offset(x, y), Offset(x + dx * arm, y), w, StrokeCap.Round)
            drawLine(c, Offset(x, y), Offset(x, y + dy * arm), w, StrokeCap.Round)
        }
        bracket(0f, 0f, 1f, 1f)
        bracket(size.width, 0f, -1f, 1f)
        bracket(0f, size.height, 1f, -1f)
        bracket(size.width, size.height, -1f, -1f)
    }
}

/** ピント合わせをタップした位置に出す印。押した実感を返すためだけのもの。 */
@Composable
private fun FocusRing(point: Offset) {
    Canvas(Modifier.fillMaxSize()) {
        val r = 30.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.9f), r, point, style = Stroke(2.dp.toPx()))
        drawCircle(Color.White.copy(alpha = 0.35f), r * 0.25f, point)
    }
}

/** 倍率の段階ボタン。小さく丸く、指の当たりを優先する。 */
@Composable
private fun ZoomChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .background(
                if (active) Color.White else Color(0xB3000000),
                CircleShape
            )
            .border(1.dp, Color.White.copy(alpha = if (active) 0f else 0.35f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (active) Ink else Color.White,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/** 過去に向かった住所の一覧。1タップで目的地に入る。 */
@Composable
private fun HistoryDialog(
    entries: List<HistoryStore.Entry>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClear: () -> Unit
) {
    var query by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sheet,
        title = { Text("履歴", color = Paper, fontSize = 18.sp) },
        text = {
            if (entries.isEmpty()) {
                Text("まだありません", color = Muted, fontSize = 14.sp)
            } else {
                val shown = remember(entries, query) {
                    if (query.isBlank()) entries
                    else entries.filter { it.address.contains(query.trim()) }
                }
                Column {
                    // 件数が増えると探すのが手間なので、町名の一部で絞り込めるようにする
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text("町名で絞り込む", color = Muted, fontSize = 14.sp) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Paper,
                            unfocusedTextColor = Paper,
                            focusedBorderColor = SignBlue,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                            cursorColor = SignBlue
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${shown.size} / ${entries.size} 件",
                        color = Muted, fontSize = 11.sp
                    )
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(shown) { e ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(e.address) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(e.address, color = Paper, fontSize = 15.sp, lineHeight = 20.sp)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    HistoryStore.relativeTime(e.time) +
                                        if (e.count > 1) " ・ ${e.count}回" else "",
                                    color = Muted, fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .clickable { onDelete(e.address) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("消す", color = Muted, fontSize = 12.sp)
                            }
                        }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (entries.isNotEmpty()) {
                TextButton(onClick = onClear) { Text("すべて消去", color = Danger) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("閉じる", color = Muted) }
        }
    )
}

@Composable
private fun AreaPickerDialog(
    current: String?,
    onDismiss: () -> Unit,
    onPick: (String?, String?) -> Unit
) {
    var pref by remember { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ink,
        title = {
            Text(
                if (pref == null) "都道府県を選ぶ" else "$pref の市区町村を選ぶ",
                color = Paper
            )
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                if (pref == null) {
                    items(AddressDictionary.prefectures()) { p ->
                        Text(
                            p,
                            color = Paper,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { pref = p }
                                .padding(vertical = 12.dp)
                        )
                    }
                } else {
                    item {
                        Text(
                            "市区町村を指定しない（$pref 全体）",
                            color = Amber,
                            fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onPick(pref, null) }
                                .padding(vertical = 12.dp)
                        )
                    }
                    items(AddressDictionary.cities(pref!!)) { c ->
                        Text(
                            c,
                            color = Paper,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onPick(pref, c) }
                                .padding(vertical = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            // 県まで決めた段階で確定できるようにする。
            // 市をまたいで配る場合は、市名をテキストから推定させたほうが融通が利く。
            if (pref != null) {
                TextButton(onClick = { onPick(pref, null) }) {
                    Text("この県全体でよい", color = Paper)
                }
            } else {
                TextButton(onClick = { onPick(null, null) }) {
                    Text("自動判定に戻す", color = Muted)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (pref == null) onDismiss() else pref = null }) {
                Text(if (pref == null) "閉じる" else "戻る", color = Muted)
            }
        }
    )
}

/** 配達エリアの記憶。毎回同じ市を配るなら固定したほうが精度が上がる。 */
private object AreaStore {
    private const val FILE = "area"
    fun prefecture(c: Context): String? =
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("pref", null)
    fun city(c: Context): String? =
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("city", null)
    fun save(c: Context, pref: String?, city: String?) {
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("pref", pref).putString("city", city).apply()
    }
}

@Composable
private fun CandidateRow(candidate: Candidate, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (selected) SignBlue else Color.White.copy(alpha = 0.05f),
                RoundedCornerShape(12.dp)
            )
            .border(
                1.dp,
                if (selected) Color.Transparent else Color.White.copy(alpha = 0.10f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            candidate.text,
            color = Paper,
            fontSize = 17.sp,
            lineHeight = 23.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        // 過去に向かった住所なら、出所より先に「履歴」を出す。最も強い根拠なので色も変える。
        if (candidate.seen) {
            Text(
                "履歴",
                color = Ink,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Amber, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            )
        } else {
            Text(
                candidate.source,
                color = if (selected) Color.White else Muted,
                fontSize = 10.sp,
                modifier = Modifier
                    .background(
                        if (selected) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }
    }
}
