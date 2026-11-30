# BOTCONTROL – Panduan Instalasi & Integrasi Windows 11 (FastAPI + MT5 + Tailscale)

Panduan ini menjelaskan cara memasang, mengonfigurasi, dan menguji backend **BotControl** di laptop **Windows 11** untuk menghubungkan aplikasi Android BotControl dengan robot trading Python Anda dan **MetaTrader 5 Desktop**.

---

## 1. Struktur Folder Backend

```text
backend/
├── .env.example                 # Template konfigurasi (salin menjadi .env)
├── requirements.txt             # Daftar library Python FastAPI & MetaTrader5
├── README_WINDOWS11.md          # Dokumentasi instalasi & troubleshooting
└── app/
    ├── __init__.py
    ├── config.py                # Pembaca konfigurasi .env (Pydantic Settings)
    ├── main.py                  # Server FastAPI, REST endpoints & WebSocket /ws/orders
    ├── models.py                # Skema JSON request/response
    ├── mt5_client.py            # Klien aktual MetaTrader 5 Desktop
    ├── robot_adapter.py         # Adapter khusus penghubung robot Python Anda (single-instance)
    └── security.py              # Autentikasi Bearer token & pencatatan audit perintah
```

---

## 2. Prasyarat di Windows 11

1. **Python 3.10 – 3.12 (64-bit)** terpasang di Windows 11.
2. **MetaTrader 5 Desktop (64-bit)** terpasang, berjalan, dan sudah login ke **Akun Demo** terlebih dahulu.
3. Aktifkan **Algo Trading** di toolbar MetaTrader 5 Desktop.
4. **Tailscale** terpasang di laptop Windows 11 dan ponsel Android (login ke akun Tailscale yang sama).

---

## 3. Instalasi FastAPI Backend

Buka **PowerShell** di folder `backend/`:

```powershell
# 1. Buat virtual environment
python -m venv .venv

# 2. Aktifkan virtual environment
.\.venv\Scripts\Activate.ps1

# 3. Install dependensi
pip install -r requirements.txt
```

---

## 4. Konfigurasi `.env`

Salin `.env.example` menjadi `.env`:

```powershell
Copy-Item .env.example .env
```

Buat API token acak yang kuat di PowerShell:

```powershell
[Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Minimum 0 -Maximum 256 }))
```

Isi file `.env` Anda:

```env
BOTCONTROL_API_TOKEN=<TEMPEL_TOKEN_ACAK_ANDA_DI_SINI>
BOTCONTROL_HOST=127.0.0.1
BOTCONTROL_PORT=8000

# Lokasi file robot Python Anda yang sudah ada (isi path lengkap file .py Anda)
ROBOT_SCRIPT_PATH=C:\Path\Ke\Robot\Anda.py
ROBOT_WORKING_DIR=C:\Path\Ke\Robot
PYTHON_EXECUTABLE=C:\Path\Ke\Robot\.venv\Scripts\python.exe

# Biarkan true selama tahap pengujian akun Demo
BOTCONTROL_DEMO_ONLY=true
PRIMARY_MARKET_SYMBOL=XAUUSD
```

---

## 5. Menghubungkan Robot Python yang Sudah Ada (Tanpa Mengubah Strategi)

`app/robot_adapter.py` menggunakan mekanisme **single-instance PID lock + file kontrol JSON** (`runtime/bot_control_state.json`) sehingga:
- Tidak membuat robot baru dan tidak menyentuh logika BUY/SELL, lot, SL/TP, maupun manajemen risiko Anda.
- Mencegah dua instance robot berjalan bersamaan.

Jika Anda ingin robot Python Anda merespons perintah `PAUSE` (berhenti buka entry baru namun tetap mengelola posisi/SL/TP) atau `EMERGENCY`, baca file `runtime/bot_control_state.json` di loop utama robot Anda, **atau unggah file robot Python Anda di chat agar adapter disesuaikan langsung tanpa mengubah strategi Anda**.

---

## 6. Menjalankan Backend FastAPI

```powershell
.\.venv\Scripts\Activate.ps1
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Pastikan tidak ada error saat startup. Backend hanya mendengarkan di `127.0.0.1:8000` (tidak terbuka langsung ke internet publik).

---

## 7. Konfigurasi Tailscale VPN & HTTPS (Tailscale Serve)

1. Pastikan Tailscale aktif di Windows 11 dan Android.
2. Jalankan perintah berikut di PowerShell (Administrator jika diminta) untuk mengekspos port `8000` secara aman melalui **HTTPS pribadi dalam jaringan Tailnet Anda**:

```powershell
tailscale serve --bg 8000
```

3. Cek URL HTTPS Tailscale Anda dengan:

```powershell
tailscale serve status
```

Contoh alamat server yang dihasilkan:
`https://laptop-win11.tail12345.ts.net`

> **Keamanan:** Alamat `.ts.net` di atas hanya dapat diakses oleh perangkat yang login ke Tailscale Anda (terenkripsi WireGuard + sertifikat TLS HTTPS). Jangan gunakan port forwarding router ke internet publik.

---

## 8. Pengujian Koneksi MT5 & Mode Akun Demo

1. Pastikan MetaTrader 5 Desktop terbuka dan login ke **Akun Demo**.
2. Uji dari PowerShell di Windows 11 (ganti `<TOKEN>` dengan `BOTCONTROL_API_TOKEN` Anda):

```powershell
$headers = @{ Authorization = "Bearer <TOKEN>" }
Invoke-RestMethod -Uri "http://127.0.0.1:8000/api/health" -Headers $headers
Invoke-RestMethod -Uri "http://127.0.0.1:8000/api/account" -Headers $headers
Invoke-RestMethod -Uri "http://127.0.0.1:8000/api/market?symbol=XAUUSD" -Headers $headers
```

3. Pastikan `mt5_status` bernilai `"CONNECTED"`, `trade_mode` bernilai `"DEMO"`, dan harga `XAUUSD` tampil sesuai Market Watch MT5.

---

## 9. Menghubungkan Aplikasi Android BotControl

1. Buka aplikasi **BotControl** di Android (aktifkan VPN Tailscale di ponsel).
2. Buka tab **Bridge**.
3. Masukkan:
   - **FastAPI Endpoint URL**: `https://<nama-pc>.<tailnet>.ts.net` (contoh: `https://win11-trading.taila1b2c.ts.net`)
   - **FastAPI Bearer Token**: token yang sama dengan `BOTCONTROL_API_TOKEN` di `.env`
4. Tekan **TEST BRIDGE** untuk memverifikasi `/api/health`, lalu tekan **SAVE & LINK**.
5. Uji perintah `START`, `PAUSE`, `RESUME`, `STOP`, dan `EMERGENCY` secara bertahap pada akun **Demo** terlebih dahulu.

---

## 10. Troubleshooting

| Masalah | Penyebab Umum | Solusi |
| :--- | :--- | :--- |
| `mt5_status: DISCONNECTED` | MT5 Desktop belum dibuka / belum login | Buka MT5 Desktop 64-bit, login akun Demo, aktifkan *Algo Trading*, lalu coba `/api/health`. |
| `401 Unauthorized` | Token di Android tidak sama dengan `.env` | Periksa `BOTCONTROL_API_TOKEN` di `.env` (tanpa spasi tambahan) dan simpan ulang di aplikasi Android. |
| `503 BOTCONTROL_API_TOKEN is not configured` | `.env` belum dibuat atau token masih placeholder | Salin `.env.example` ke `.env` dan isi token acak yang valid. |
| `ROBOT_SCRIPT_PATH not found` | Path file robot di `.env` salah | Masukkan path lengkap file `.py` robot Anda (gunakan tanda kutip jika ada spasi). |
| Android tidak bisa menghubungi URL | Tailscale belum aktif atau `tailscale serve` belum jalan | Pastikan VPN Tailscale aktif di kedua perangkat dan jalankan `tailscale serve status` di Windows 11. |
| `Blocked by BOTCONTROL_DEMO_ONLY` | Akun MT5 aktif adalah akun Real | Gunakan akun Demo saat pengujian; ubah `BOTCONTROL_DEMO_ONLY=false` hanya jika sudah siap produksi. |
