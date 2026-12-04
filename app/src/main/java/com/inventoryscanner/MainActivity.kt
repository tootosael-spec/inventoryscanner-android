package com.inventoryscanner

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import okhttp3.OkHttpClient
import okhttp3.Request
import org.dhatim.fastexcel.Workbook
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private val products = mutableListOf<Product>()
    private lateinit var adapter: ProductAdapter
    private lateinit var nameView: TextView
    private lateinit var quantity: EditText
    private lateinit var addButton: Button
    private var scannedCode: String? = null
    private var scannedName = ""
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val http = OkHttpClient()
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) startCamera() else toast("يلزم السماح بالكاميرا لمسح الباركود") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        nameView = findViewById(R.id.productName)
        quantity = findViewById(R.id.quantityInput)
        addButton = findViewById(R.id.addButton)
        adapter = ProductAdapter(products) { i -> products.removeAt(i); adapter.notifyItemRemoved(i) }
        findViewById<RecyclerView>(R.id.productsList).apply { layoutManager = LinearLayoutManager(this@MainActivity); adapter = this@MainActivity.adapter }
        addButton.setOnClickListener { addProduct() }
        findViewById<Button>(R.id.exportButton).setOnClickListener { exportExcel() }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera() else permission.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(findViewById<PreviewView>(R.id.previewView).surfaceProvider) }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            val scanner = BarcodeScanning.getClient()
            analysis.setAnalyzer(cameraExecutor) { proxy ->
                val media = proxy.image
                if (media == null) { proxy.close(); return@setAnalyzer }
                val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                scanner.process(input).addOnSuccessListener { codes ->
                    val value = codes.firstOrNull()?.rawValue
                    if (!value.isNullOrBlank() && value != scannedCode) {
                        scannedCode = value
                        runOnUiThread { nameView.text = "تمت قراءة: $value"; addButton.isEnabled = true }
                        lookupProduct(value)
                    }
                }.addOnCompleteListener { proxy.close() }
            }
            try { provider.unbindAll(); provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis) }
            catch (e: Exception) { toast("تعذر تشغيل الكاميرا") }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun lookupProduct(code: String) {
        Thread {
            var result = ""
            try {
                val request = Request.Builder().url("https://world.openfoodfacts.org/api/v2/product/$code?fields=product_name,product_name_ar").header("User-Agent", "InventoryScanner/1.0").build()
                http.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string().orEmpty()
                        val ar = Regex("\"product_name_ar\"\\s*:\\s*\"([^\"]*)\"").find(body)?.groupValues?.get(1)
                        val en = Regex("\"product_name\"\\s*:\\s*\"([^\"]*)\"").find(body)?.groupValues?.get(1)
                        result = (ar?.takeIf { it.isNotBlank() } ?: en).orEmpty()
                    }
                }
            } catch (_: Exception) {}
            runOnUiThread {
                if (scannedCode == code) {
                    scannedName = result.ifBlank { "منتج غير معروف" }
                    nameView.text = "$scannedName\nالباركود: $code"
                }
            }
        }.start()
    }

    private fun addProduct() {
        val code = scannedCode ?: return
        val count = quantity.text.toString().toIntOrNull()?.takeIf { it > 0 } ?: run { toast("أدخل كمية صحيحة"); return }
        val existing = products.indexOfFirst { it.barcode == code }
        if (existing >= 0) { products[existing] = products[existing].copy(quantity = products[existing].quantity + count); adapter.notifyItemChanged(existing) }
        else { products.add(Product(code, scannedName.ifBlank { "منتج غير معروف" }, count)); adapter.notifyItemInserted(products.lastIndex) }
        scannedCode = null; scannedName = ""; nameView.text = "امسح المنتج التالي"; addButton.isEnabled = false; quantity.setText("1")
    }

    private fun exportExcel() {
        if (products.isEmpty()) { toast("لا توجد منتجات للتصدير"); return }
        try {
            val temp = File(cacheDir, "inventory.xlsx")
            temp.outputStream().use { stream ->
                val workbook = Workbook(stream, "InventoryScanner", "1.0")
                val sheet = workbook.newWorksheet("الجرد")
                sheet.value(0, 0, "الباركود"); sheet.value(0, 1, "اسم المنتج"); sheet.value(0, 2, "الكمية")
                products.forEachIndexed { i, p -> sheet.value(i + 1, 0, p.barcode); sheet.value(i + 1, 1, p.name); sheet.value(i + 1, 2, p.quantity) }
                workbook.finish()
            }
            val uri = if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, "inventory.xlsx"); put(MediaStore.Downloads.MIME_TYPE, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"); put(MediaStore.Downloads.RELATIVE_PATH, "Download") }
                val out = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("تعذر إنشاء الملف")
                contentResolver.openOutputStream(out)?.use { temp.inputStream().copyTo(it) } ?: error("تعذر كتابة الملف")
                out
            } else {
                val out = File(getExternalFilesDir(null), "inventory.xlsx")
                temp.copyTo(out, overwrite = true)
                androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", out)
            }
            val share = Intent(Intent.ACTION_SEND).apply { type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            startActivity(Intent.createChooser(share, "مشاركة ملف الجرد"))
            toast("تم إنشاء ملف Excel")
        } catch (e: Exception) { toast("فشل التصدير: ${e.message}") }
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    override fun onDestroy() { super.onDestroy(); cameraExecutor.shutdown() }
}
