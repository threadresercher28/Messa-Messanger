#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Мессенджер (PyQt5 + QWebEngineView): регистрация/авторизация, валидация ников,
Instagram-верификация, контакты, поиск по чатам/сообщениям/группам/каналам,
LAN клиент->клиент, HTTP/HTTPS-звонки в стиле Skype с отключением микрофона."""
import asyncio
import base64
import datetime
import hashlib
import hmac
import html
import io
import json
import mimetypes
import os
import re
import secrets
import shutil
import socket
import struct
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
import zlib
from PyQt5.QtCore import QByteArray, QFile, QIODevice, QObject, Qt, QTimer, QUrl, pyqtSignal, pyqtSlot
from PyQt5.QtGui import QColor, QDesktopServices, QFont, QIcon, QPainter, QPixmap
from PyQt5.QtNetwork import QNetworkAccessManager, QNetworkReply, QNetworkRequest
from PyQt5.QtWebChannel import QWebChannel
from PyQt5.QtWebEngineWidgets import QWebEnginePage, QWebEngineSettings, QWebEngineView
from PyQt5.QtWidgets import QApplication, QFileDialog, QMainWindow, QSystemTrayIcon
try:
    import pyaudio
    AUDIO_AVAILABLE = True
except Exception:  # noqa: BLE001
    AUDIO_AVAILABLE = False

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
DATA_FILE = os.path.join(BASE_DIR, "messenger_data.json")
MEDIA_DIR = os.path.join(BASE_DIR, "messenger_media")
DEFAULT_SERVER = "http://stopmalwareservice.pythonanywhere.com:80"
VERIFY_URL_TEMPLATE = "https://slander127.x122.mx/mesa/check-verf.php?nick={nick}"
MAX_NET_FILE = 5 * 1024 * 1024
SAVED_ID = "saved"
LAN_UDP_PORT = 38765
LAN_TCP_PORT = 38766
NICK_RE = re.compile(r"^[a-zA-Z0-9_]{3,24}$")
AV_COLORS = ["av0", "av1", "av2", "av3", "av4", "av5", "av6"]
REACTIONS = ["👍", "❤️", "😂", "😮", "😢", "🔥", "🎉", "👎"]
EMOJIS = [
    "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "😉", "😊", "😇", "🥰", "😍",
    "🤩", "😘", "😋", "😎", "🤔", "🤗", "🤫", "🤭", "😏", "😴", "😢", "😭", "😤", "😡",
    "🥳", "😱", "👍", "👎", "👏", "🙏", "💪", "🤝", "👌", "✌️", "🎉", "🔥", "❤️", "💔",
    "⭐", "✅", "❌", "⚡", "☀️", "🌙", "🍕", "☕", "🎵", "📷", "💻", "🎁", "🚀", "💯"
]
MONTHS = [
    "января", "февраля", "марта", "апреля", "мая", "июня",
    "июля", "августа", "сентября", "октября", "ноября", "декабря"
]
WEEKDAYS = ["пн", "вт", "ср", "чт", "пт", "сб", "вс"]
DH_PRIME = int(
    "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E088A67CC74"
    "020BBEA63B139B22514A08798E3404DDEF9519B3CD3A431B302B0A6DF25F1437"
    "4FE1356D6D51C245E485B576625E7EC6F44C42E9A637ED6B0BFF5CB6F406B7ED"
    "EE386BFB5A899FA5AE9F24117C4B1FE649286651ECE45B3DC2007CB8A163BF05"
    "98DA48361C55D39A69163FA8FD24CF5F83655D23DCA3AD961C62F356208552BB"
    "9ED529077096966D670C354E4ABC9804F1746C08CA18217C32905E462E36CE3B"
    "E39E772C180E86039B2783A2EC07A28FB5C55DF06F4C52C9DE2BCBF695581718"
    "3995497CEA956AE515D2261898FA051015728E5A8AACAA68FFFFFFFFFFFFFFFF", 16
)
DH_GEN = 2

ICONS = {
    "MENU": '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 7h16M4 12h16M4 17h16"/></svg>',
    "SEARCH": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><path d="M20 20l-4.2-4.2"/></svg>',
    "BACK": '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M15 18l-6-6 6-6"/></svg>',
    "DOTS": '<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><circle cx="12" cy="5" r="1.9"/><circle cx="12" cy="12" r="1.9"/><circle cx="12" cy="19" r="1.9"/></svg>',
    "UP": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 15l6-6 6 6"/></svg>',
    "DOWN": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 9l6 6 6-6"/></svg>',
    "CLIP": '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21.4 11.1l-9.2 9.2a5.5 5.5 0 01-7.8-7.8l9.5-9.5a3.7 3.7 0 015.2 5.2l-9.2 9.2a1.9 1.9 0 01-2.7-2.7l8.5-8.5"/></svg>',
    "SMILE": '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><path d="M8.5 14.5c1 1.3 2.2 2 3.5 2s2.5-.7 3.5-2"/><circle cx="9" cy="10" r="1.1" fill="currentColor" stroke="none"/><circle cx="15" cy="10" r="1.1" fill="currentColor" stroke="none"/></svg>',
    "SEND": '<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M3.4 20.3L21.2 12 3.4 3.7l.1 6.4 12.1 1.9-12.1 1.9-.1 6.4z"/></svg>',
    "REPLY": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 17l-5-5 5-5"/><path d="M4 12h11a5 5 0 015 5v1"/></svg>',
    "EDIT": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 013 3L7 19l-4 1 1-4 12.5-12.5z"/></svg>',
    "FILE": '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M14 2H6a2 2 0 00-2 2v16a2 2 0 002 2h12a2 2 0 002-2V8z"/><path d="M14 2v6h6"/></svg>',
    "BOOKMARK": '<svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M6 3h12a1 1 0 011 1v17l-7-4-7 4V4a1 1 0 011-1z"/></svg>',
    "PIN": '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 17v5"/><path d="M9 10.8V4h6v6.8l2 2.2v2H7v-2l2-2.2z"/></svg>',
    "MUTE": '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M11 5L6 9H3v6h3l5 4V5z"/><path d="M22 9l-6 6M16 9l6 6"/></svg>',
    "LOCK": '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 018 0v4"/></svg>',
    "TIMER": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 1.5M9.5 2h5"/></svg>',
    "USER": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="8" r="4"/><path d="M4 20c0-3.3 3.6-6 8-6s8 2.7 8 6"/></svg>',
    "USERS": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c0-3 3-5.2 6.5-5.2s6.5 2.2 6.5 5.2"/><circle cx="17" cy="9" r="2.5"/><path d="M17 15c2.7 0 4.8 1.8 4.8 4.2"/></svg>',
    "CHANNEL": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 11l15-6v14L3 13v-2z"/><path d="M18 8.5a3.5 3.5 0 010 7"/></svg>',
    "CHAT_PLUS": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M21 15a2 2 0 01-2 2H7l-4 4V5a2 2 0 012-2h9"/><path d="M18 4v6M15 7h6"/></svg>',
    "LAN": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><rect x="9" y="2" width="6" height="5" rx="1"/><rect x="3" y="17" width="6" height="5" rx="1"/><rect x="15" y="17" width="6" height="5" rx="1"/><path d="M12 7v5M6 17v-5h12v5"/></svg>',
    "BLE": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M6.5 6.5l11 11L12 23V1l5.5 5.5-11 11"/></svg>',
    "RADAR": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="2"/><path d="M16.2 7.8a6 6 0 010 8.4M7.8 16.2a6 6 0 010-8.4"/><path d="M19 5a10 10 0 010 14M5 19a10 10 0 010-14"/></svg>',
    "MOON": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M21 12.8A9 9 0 1111.2 3a7 7 0 009.8 9.8z"/></svg>',
    "SUN": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>',
    "GEAR": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 00.33 1.82l.06.06a2 2 0 01-2.83 2.83l-.06-.06a1.65 1.65 0 00-1.82-.33 1.65 1.65 0 00-1 1.51V21a2 2 0 01-4 0v-.09A1.65 1.65 0 009 19.4a1.65 1.65 0 00-1.82.33l-.06.06a2 2 0 01-2.83-2.83l.06-.06a1.65 1.65 0 00.33-1.82 1.65 1.65 0 00-1.51-1H3a2 2 0 010-4h.09A1.65 1.65 0 004.6 9a1.65 1.65 0 00-.33-1.82l-.06-.06a2 2 0 012.83-2.83l.06.06a1.65 1.65 0 001.82.33H9a1.65 1.65 0 001-1.51V3a2 2 0 014 0v.09a1.65 1.65 0 001 1.51 1.65 1.65 0 001.82-.33l.06-.06a2 2 0 012.83 2.83l-.06.06a1.65 1.65 0 00-.33 1.82V9a1.65 1.65 0 001.51 1H21a2 2 0 010 4h-.09a1.65 1.65 0 00-1.51 1z"/></svg>',
    "INFO": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><path d="M12 16v-4M12 8h.01"/></svg>',
    "CALL": '<svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 16.9v3a2 2 0 01-2.2 2 19.8 19.8 0 01-8.6-3.1 19.5 19.5 0 01-6-6 19.8 19.8 0 01-3.1-8.7A2 2 0 014.1 2h3a2 2 0 012 1.7c.1.9.4 1.8.7 2.6a2 2 0 01-.45 2.1L8.1 9.3a16 16 0 006.6 6.6l1.3-1.3a2 2 0 012.1-.45c.8.3 1.7.6 2.6.7A2 2 0 0122 16.9z"/></svg>',
    "CALL_END": '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M10.68 13.31a16 16 0 003.41 2.6l1.27-1.27a2 2 0 012.11-.45 12.84 12.84 0 002.81.7 2 2 0 011.72 2v3a2 2 0 01-2.18 2 19.79 19.79 0 01-8.63-3.07 19.42 19.42 0 01-3.33-2.67m-2.67-3.34a19.79 19.79 0 01-3.07-8.63A2 2 0 014.11 2h3a2 2 0 012 1.72 12.84 12.84 0 00.7 2.81 2 2 0 01-.45 2.11L8.09 9.91"/><line x1="23" y1="1" x2="1" y2="23"/></svg>',
    "MIC_ON": '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><rect x="9" y="2" width="6" height="11" rx="3"/><path d="M5 10a7 7 0 0014 0M12 17v5M8 22h8"/></svg>',
    "MIC_OFF": '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><rect x="9" y="2" width="6" height="11" rx="3"/><path d="M5 10a7 7 0 0014 0M12 17v5M8 22h8"/><line x1="23" y1="1" x2="1" y2="23"/></svg>',
    "PLUS": '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><path d="M12 5v14M5 12h14"/></svg>',
    "TRASH": '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14"/></svg>',
    "LOGOUT": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 21H5a2 2 0 01-2-2V5a2 2 0 012-2h4"/><path d="M16 17l5-5-5-5"/><path d="M21 12H9"/></svg>',
    "CLOSE": '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><path d="M18 6L6 18M6 6l12 12"/></svg>',
}

IG_VERIFIED_BADGE = (
    '<span class="ig-verf" title="Подтверждённый аккаунт">'
    '<svg width="16" height="16" viewBox="0 0 24 24" fill="none">'
    '<path d="M12 2.2l2.4 1.6 2.8-.3 1.1 2.6 2.5 1.3-.3 2.8 1.6 2.4-1.6 2.4.3 2.8-2.5 1.3-1.1 2.6-2.8-.3L12 21.8l-2.4-1.6-2.8.3-1.1-2.6-2.5-1.3.3-2.8-1.6-2.4 1.6-2.4-.3-2.8 2.5-1.3 1.1-2.6 2.8.3L12 2.2z" fill="#0095F6"/>'
    '<path d="M8.3 12.3l2.4 2.4 5.1-5.2" stroke="#FFFFFF" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"/>'
    '</svg></span>'
)
TICK_SENDING = '<svg class="tick" width="14" height="14" viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.4"><circle cx="7" cy="7" r="5.5"/><path d="M7 4v3.2l2 1.2"/></svg>'
TICK_ONE = '<svg class="tick" width="16" height="12" viewBox="0 0 16 12" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M2 6.5l3 3L11 2.5"/></svg>'
TICK_TWO = '<svg class="tick" width="18" height="12" viewBox="0 0 18 12" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M1.5 6.5l3 3L10.5 2.5"/><path d="M8 9.5L15.5 2.5"/></svg>'
TICK_ERR = '<svg class="tick err" width="14" height="14" viewBox="0 0 14 14"><circle cx="7" cy="7" r="6" fill="currentColor"/><path d="M7 3.5v4.2M7 9.6v.6" stroke="#fff" stroke-width="1.6" stroke-linecap="round"/></svg>'


def validate_nick(nick):
    n = (nick or "").strip().lstrip("@")
    if not n:
        return False, "Введите ник (@username)."
    if not NICK_RE.match(n):
        return False, "Ник должен содержать 3–24 символа: латинские буквы, цифры или _."
    return True, n


def hash_password(password, salt=None):
    salt = salt or secrets.token_hex(16)
    digest = hashlib.pbkdf2_hmac("sha256", (password or "").encode("utf-8"), salt.encode("utf-8"), 120000).hex()
    return f"{salt}${digest}"


def verify_password(password, stored):
    if not stored or "$" not in stored:
        return bool(password)
    salt, expected = stored.split("$", 1)
    actual = hashlib.pbkdf2_hmac("sha256", (password or "").encode("utf-8"), salt.encode("utf-8"), 120000).hex()
    return hmac.compare_digest(actual, expected)


def dh_generate_keypair():
    priv = secrets.randbelow(DH_PRIME - 3) + 2
    pub = pow(DH_GEN, priv, DH_PRIME)
    return hex(priv)[2:], hex(pub)[2:]


def dh_shared_secret(priv_hex, peer_pub_hex):
    priv = int(priv_hex, 16)
    peer_pub = int(peer_pub_hex, 16)
    if peer_pub <= 1 or peer_pub >= DH_PRIME - 1:
        raise ValueError("Invalid DH public key")
    shared = pow(peer_pub, priv, DH_PRIME)
    return hashlib.sha256(str(shared).encode("ascii")).digest()


def key_fingerprint_emojis(key_bytes):
    if not key_bytes:
        return "🔑❓"
    h = hashlib.sha256(key_bytes).digest()
    pool = ["🔐", "🛡️", "🦊", "🐺", "🦅", "🐉", "⚡", "🔥", "❄️", "🌊", "🍀", "💎", "🚀", "🛰️", "🎯", "🧭"]
    return "".join(pool[b % len(pool)] for b in h[:4])


def e2e_encrypt(key_bytes, plaintext):
    iv = os.urandom(16)
    raw = plaintext.encode("utf-8")
    out = bytearray(len(raw))
    counter = 0
    for offset in range(0, len(raw), 32):
        block_key = hmac.new(key_bytes, iv + counter.to_bytes(4, "big"), hashlib.sha256).digest()
        chunk = raw[offset:offset + 32]
        for i, b in enumerate(chunk):
            out[offset + i] = b ^ block_key[i]
        counter += 1
    mac = hmac.new(key_bytes, iv + bytes(out), hashlib.sha256).digest()[:16]
    return base64.b64encode(iv + mac + bytes(out)).decode("ascii")


def e2e_decrypt(key_bytes, b64_cipher):
    blob = base64.b64decode(b64_cipher)
    if len(blob) < 32:
        raise ValueError("Ciphertext too short")
    iv, mac, ct = blob[:16], blob[16:32], blob[32:]
    expected_mac = hmac.new(key_bytes, iv + ct, hashlib.sha256).digest()[:16]
    if not hmac.compare_digest(mac, expected_mac):
        raise ValueError("MAC verification failed")
    out = bytearray(len(ct))
    counter = 0
    for offset in range(0, len(ct), 32):
        block_key = hmac.new(key_bytes, iv + counter.to_bytes(4, "big"), hashlib.sha256).digest()
        chunk = ct[offset:offset + 32]
        for i, b in enumerate(chunk):
            out[offset + i] = b ^ block_key[i]
        counter += 1
    return out.decode("utf-8")


class LanPeerTransport(QObject):
    packet_received = pyqtSignal(dict, str)
    peers_updated = pyqtSignal(dict)

    def __init__(self, get_nick_fn, udp_port=LAN_UDP_PORT, tcp_port=LAN_TCP_PORT, parent=None):
        super().__init__(parent)
        self._get_nick = get_nick_fn
        self._udp_port = udp_port
        self._tcp_port = tcp_port
        self._stop = threading.Event()
        self._peers = {}
        self._lock = threading.Lock()
        self._threads = []

    def start(self):
        if self._threads:
            return
        self._stop.clear()
        for target, name in (
            (self._tcp_server_loop, "lan-tcp"),
            (self._udp_listen_loop, "lan-udp-rx"),
            (self._udp_announce_loop, "lan-udp-tx"),
        ):
            t = threading.Thread(target=target, name=name, daemon=True)
            t.start()
            self._threads.append(t)

    def stop(self):
        self._stop.set()
        self._threads = []

    def peers_snapshot(self):
        now = time.time()
        with self._lock:
            alive = {k: dict(v) for k, v in self._peers.items() if now - v.get("seen", 0) < 15.0}
            self._peers = alive
        return alive

    def get_peer_endpoint(self, nick):
        clean = (nick or "").strip().lstrip("@").lower()
        snap = self.peers_snapshot()
        return snap.get(clean)

    def _tcp_server_loop(self):
        srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        srv.settimeout(1.0)
        try:
            srv.bind(("0.0.0.0", self._tcp_port))
            srv.listen(16)
        except OSError as e:
            print("[lan-tcp] bind failed:", e)
            return
        while not self._stop.is_set():
            try:
                conn, addr = srv.accept()
            except socket.timeout:
                continue
            except OSError:
                break
            threading.Thread(target=self._handle_conn, args=(conn, addr[0]), daemon=True).start()
        try:
            srv.close()
        except OSError:
            pass

    def _handle_conn(self, conn, ip):
        conn.settimeout(5.0)
        try:
            chunks = []
            while True:
                data = conn.recv(65536)
                if not data:
                    break
                chunks.append(data)
            raw = b"".join(chunks)
            if raw:
                pkt = json.loads(raw.decode("utf-8"))
                if isinstance(pkt, dict):
                    sender = str(pkt.get("from") or "").strip().lstrip("@")
                    if sender:
                        with self._lock:
                            self._peers[sender.lower()] = {
                                "nick": sender,
                                "ip": ip,
                                "port": int(pkt.get("tcp_port") or self._tcp_port),
                                "seen": time.time(),
                            }
                        self.packet_received.emit(pkt, ip)
        except Exception as e:  # noqa: BLE001
            print("[lan-tcp] recv error:", e)
        finally:
            try:
                conn.close()
            except OSError:
                pass

    def _udp_listen_loop(self):
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        try:
            sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
        except OSError:
            pass
        sock.settimeout(1.0)
        try:
            sock.bind(("0.0.0.0", self._udp_port))
        except OSError as e:
            print("[lan-udp] bind failed:", e)
            return
        while not self._stop.is_set():
            try:
                data, addr = sock.recvfrom(2048)
            except socket.timeout:
                self._prune_and_emit()
                continue
            except OSError:
                break
            try:
                msg = json.loads(data.decode("utf-8"))
                if msg.get("type") == "lan_hello":
                    nick = str(msg.get("nick") or "").strip().lstrip("@")
                    my_nick = (self._get_nick() or "").strip().lstrip("@")
                    if nick and nick.lower() != my_nick.lower():
                        with self._lock:
                            self._peers[nick.lower()] = {
                                "nick": nick,
                                "ip": addr[0],
                                "port": int(msg.get("tcp_port") or self._tcp_port),
                                "seen": time.time(),
                            }
                        self._prune_and_emit()
            except Exception:  # noqa: BLE001
                pass
        try:
            sock.close()
        except OSError:
            pass

    def _prune_and_emit(self):
        snap = self.peers_snapshot()
        self.peers_updated.emit(snap)

    def _udp_announce_loop(self):
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
        while not self._stop.is_set():
            my_nick = (self._get_nick() or "").strip().lstrip("@")
            if my_nick:
                payload = json.dumps({
                    "type": "lan_hello",
                    "nick": my_nick,
                    "tcp_port": self._tcp_port,
                }, ensure_ascii=False).encode("utf-8")
                for target_ip in ("255.255.255.255", "127.0.0.1"):
                    try:
                        sock.sendto(payload, (target_ip, self._udp_port))
                    except OSError:
                        pass
            self._stop.wait(4.0)
        try:
            sock.close()
        except OSError:
            pass

    def send_packet(self, target_nick, pkt, done_cb, explicit_ip=None, explicit_port=None):
        def _worker():
            ep = None
            if explicit_ip:
                ep = {"ip": explicit_ip, "port": int(explicit_port or self._tcp_port)}
            else:
                ep = self.get_peer_endpoint(target_nick)
            if not ep:
                done_cb(False)
                return
            s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            s.settimeout(4.0)
            try:
                s.connect((ep["ip"], int(ep["port"])))
                out_pkt = dict(pkt)
                out_pkt.setdefault("tcp_port", self._tcp_port)
                s.sendall(json.dumps(out_pkt, ensure_ascii=False).encode("utf-8"))
                done_cb(True)
            except Exception as e:  # noqa: BLE001
                print("[lan-tcp] send error:", e)
                done_cb(False)
            finally:
                try:
                    s.close()
                except OSError:
                    pass
        threading.Thread(target=_worker, daemon=True).start()


class HttpCallManager(QObject):
    signal_received = pyqtSignal(dict)
    audio_chunk_received = pyqtSignal(str, str)

    def __init__(self, get_server_url_fn, get_nick_fn, lan_transport=None, parent=None):
        super().__init__(parent)
        self._get_server_url = get_server_url_fn
        self._get_nick = get_nick_fn
        self._lan = lan_transport
        self.mic_muted = False
        self._audio_stop = threading.Event()
        self._audio_thread = None
        self._active_peer = ""
        self._call_id = ""
        self._pa = None
        self._out_stream = None

    def set_muted(self, muted):
        self.mic_muted = bool(muted)

    def send_signal(self, to_nick, action, call_id, extra=None):
        pkt = {
            "kind": "call_signal",
            "action": action,
            "call_id": call_id,
            "from": self._get_nick(),
            "to": to_nick,
            "ts": time.time(),
        }
        if extra:
            pkt.update(extra)
        if self._lan and self._lan.get_peer_endpoint(to_nick):
            self._lan.send_packet(to_nick, pkt, lambda ok: None if ok else self._post_http_signal(pkt))
        else:
            self._post_http_signal(pkt)

    def _post_http_signal(self, pkt):
        def _req():
            try:
                base = self._get_server_url("")
                url = base.rstrip("/") + "/call/signal"
                req = urllib.request.Request(
                    url,
                    data=json.dumps(pkt, ensure_ascii=False).encode("utf-8"),
                    headers={"Content-Type": "application/json"},
                    method="POST",
                )
                with urllib.request.urlopen(req, timeout=4.0):
                    pass
            except Exception:  # noqa: BLE001
                pass
        threading.Thread(target=_req, daemon=True).start()

    def start_audio_stream(self, peer_nick, call_id):
        self.stop_audio_stream()
        self._active_peer = peer_nick
        self._call_id = call_id
        self._audio_stop.clear()
        if AUDIO_AVAILABLE:
            try:
                self._pa = pyaudio.PyAudio()
                self._out_stream = self._pa.open(
                    format=pyaudio.paInt16, channels=1, rate=16000, output=True, frames_per_buffer=1024
                )
            except Exception as e:  # noqa: BLE001
                print("[call-audio] output init error:", e)
                self._out_stream = None
        self._audio_thread = threading.Thread(target=self._mic_loop, daemon=True)
        self._audio_thread.start()

    def stop_audio_stream(self):
        self._audio_stop.set()
        self._active_peer = ""
        self._call_id = ""
        if self._out_stream:
            try:
                self._out_stream.stop_stream()
                self._out_stream.close()
            except Exception:  # noqa: BLE001
                pass
        self._out_stream = None
        if self._pa:
            try:
                self._pa.terminate()
            except Exception:  # noqa: BLE001
                pass
        self._pa = None

    def play_audio_b64(self, b64_pcm):
        if not self._out_stream or not b64_pcm:
            return
        try:
            raw = base64.b64decode(b64_pcm)
            self._out_stream.write(raw)
        except Exception:  # noqa: BLE001
            pass

    def _mic_loop(self):
        in_stream = None
        pa_in = None
        if AUDIO_AVAILABLE:
            try:
                pa_in = pyaudio.PyAudio()
                in_stream = pa_in.open(
                    format=pyaudio.paInt16, channels=1, rate=16000, input=True, frames_per_buffer=1024
                )
            except Exception as e:  # noqa: BLE001
                print("[call-audio] input init error:", e)
                in_stream = None
        while not self._audio_stop.is_set():
            peer = self._active_peer
            cid = self._call_id
            if not peer or not cid:
                break
            if self.mic_muted:
                self._audio_stop.wait(0.1)
                continue
            if in_stream:
                try:
                    pcm = in_stream.read(1024, exception_on_overflow=False)
                except Exception:  # noqa: BLE001
                    pcm = b"\x00" * 2048
            else:
                pcm = b"\x00" * 2048
            pkt = {
                "kind": "call_audio",
                "call_id": cid,
                "from": self._get_nick(),
                "to": peer,
                "pcm": base64.b64encode(pcm).decode("ascii"),
            }
            if self._lan and self._lan.get_peer_endpoint(peer):
                self._lan.send_packet(peer, pkt, lambda ok: None)
            else:
                try:
                    url = self._get_server_url("").rstrip("/") + "/call/audio"
                    req = urllib.request.Request(
                        url,
                        data=json.dumps(pkt).encode("utf-8"),
                        headers={"Content-Type": "application/json"},
                        method="POST",
                    )
                    with urllib.request.urlopen(req, timeout=2.0):
                        pass
                except Exception:  # noqa: BLE001
                    pass
            self._audio_stop.wait(0.06)
        if in_stream:
            try:
                in_stream.stop_stream()
                in_stream.close()
            except Exception:  # noqa: BLE001
                pass
        if pa_in:
            try:
                pa_in.terminate()
            except Exception:  # noqa: BLE001
                pass


# ================== HTML страница ==================
PAGE = r"""<!DOCTYPE html>
<html lang="ru"><head><meta charset="UTF-8"><title>Мессенджер</title>
<style>
:root{--bg:#0e1621;--panel:#17212b;--panel2:#1e2c3a;--hover:#202b36;--active:#2b5278;--text:#f5f5f5;
--dim:#7f91a4;--accent:#5288c1;--link:#6ab3f3;--out:#2b5278;--in:#182533;--field:#242f3d;--line:#0b1118;
--meta-in:#6d7f8f;--meta-out:#7da8d3;--tick:#6ab3f3;--danger:#ec3942;--secret:#4fae4e;--ig:#0095F6;
--shadow:0 6px 24px rgba(0,0,0,.45);--wall:radial-gradient(circle at 25% 20%,#172534 0,#0e1621 65%);
--sel:rgba(106,179,243,.28);--radius:15px;--msize:14px}
body.light{--bg:#fff;--panel:#fff;--panel2:#fff;--hover:#f4f4f5;--active:#3390ec;--text:#000;--dim:#707579;
--accent:#3390ec;--link:#3390ec;--out:#effdde;--in:#fff;--field:#f1f1f1;--line:#dadce0;--meta-in:#a1aab3;
--meta-out:#4fae4e;--tick:#4fae4e;--shadow:0 6px 24px rgba(0,0,0,.16);
--wall:linear-gradient(160deg,#d9e6b8 0%,#b9d29a 50%,#9cc489 100%);--sel:rgba(51,144,236,.22)}
*{margin:0;padding:0;box-sizing:border-box}
::-webkit-scrollbar{width:6px;height:6px}::-webkit-scrollbar-thumb{background:rgba(128,140,155,.45);border-radius:3px}
html,body{height:100%}
body{font-family:"Segoe UI",Roboto,"Helvetica Neue",Arial,sans-serif;background:var(--bg);color:var(--text);overflow:hidden;font-size:var(--msize)}
svg{display:block}
.ig-verf{display:inline-flex;align-items:center;vertical-align:middle;flex-shrink:0;line-height:1}
.app{display:flex;height:100%}
.sidebar{width:350px;min-width:260px;background:var(--panel);display:flex;flex-direction:column;border-right:1px solid var(--line)}
.side-head{display:flex;align-items:center;gap:8px;padding:8px 10px;position:relative}
.ibtn{width:40px;height:40px;border:none;border-radius:50%;background:transparent;color:var(--dim);cursor:pointer;display:flex;align-items:center;justify-content:center;flex-shrink:0;position:relative}
.ibtn:hover{background:var(--hover);color:var(--text)}
.ibtn.active-mic{background:rgba(236,57,66,.2);color:var(--danger)}
.send{color:var(--accent)}.send:hover{color:var(--accent)}
.search-wrap{flex:1;display:flex;align-items:center;gap:8px;background:var(--field);border-radius:20px;padding:0 12px;height:38px;color:var(--dim);border:2px solid transparent}
.search-wrap:focus-within{border-color:var(--accent);background:var(--panel)}
.search-wrap input{flex:1;background:transparent;border:none;color:var(--text);font-size:14px;outline:none;min-width:0}
.clear{border:none;background:transparent;color:var(--dim);cursor:pointer;font-size:14px;display:none}
.search-wrap.has .clear{display:block}
.menu{display:none;position:absolute;top:52px;left:8px;background:var(--panel2);border-radius:10px;box-shadow:var(--shadow);padding:0 0 6px;min-width:270px;z-index:50;max-height:calc(100vh - 64px);overflow-y:auto}
.menu.open{display:block}
.menu div[data-act]{display:flex;align-items:center;gap:12px;padding:9px 16px;cursor:pointer}
.menu div[data-act]:hover{background:var(--hover)}
.mi{width:20px;height:20px;display:inline-flex;align-items:center;justify-content:center;color:var(--dim);flex-shrink:0}
.me{padding:14px 16px 12px;border-bottom:1px solid var(--line);margin-bottom:6px;cursor:pointer;display:flex;align-items:center;gap:12px}
.me:hover{background:var(--hover)}
.me-info{min-width:0;flex:1}
.me-name{font-weight:600;font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;display:flex;align-items:center;gap:5px}
.me-sub{display:block;font-weight:400;color:var(--dim);font-size:12px;margin-top:2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.chat-list{flex:1;overflow-y:auto;padding:0 6px 6px}
.search-sec{font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:.4px;color:var(--link);padding:10px 10px 4px}
.chat-item{display:flex;gap:10px;padding:7px 9px;cursor:pointer;border-radius:10px;align-items:center}
.chat-item:hover{background:var(--hover)}
.chat-item.active{background:var(--active);color:#fff}
.chat-item.active .chat-time,.chat-item.active .chat-preview,.chat-item.active .pv-name,.chat-item.active .tick,.chat-item.active .pin-ic,.chat-item.active .sec-ic{color:rgba(255,255,255,.85)!important}
.chat-item.active .badge{background:#fff;color:var(--active)}
.avatar{width:52px;height:52px;border-radius:50%;flex-shrink:0;display:flex;align-items:center;justify-content:center;font-weight:600;font-size:19px;color:#fff;user-select:none}
.avatar.sm{width:42px;height:42px;font-size:16px}
.avatar.lg{width:76px;height:76px;font-size:28px}
.avatar.xl{width:96px;height:96px;font-size:34px}
.av0{background:linear-gradient(#ff885e,#ff516a)}.av1{background:linear-gradient(#ffcd6a,#ffa85c)}
.av2{background:linear-gradient(#82b1ff,#665fff)}.av3{background:linear-gradient(#a0de7e,#54cb68)}
.av4{background:linear-gradient(#53edd6,#28c9b7)}.av5{background:linear-gradient(#72d5fd,#2a9ef1)}
.av6{background:linear-gradient(#e0a2f3,#d669ed)}.avs{background:linear-gradient(#72d5fd,#2a9ef1)}
.chat-info{flex:1;min-width:0}
.chat-row{display:flex;justify-content:space-between;align-items:center;gap:6px}
.chat-row+.chat-row{margin-top:3px}
.chat-name{font-weight:600;font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;display:flex;align-items:center;gap:5px;min-width:0}
.chat-name.secret{color:var(--secret)}
.chat-item.active .chat-name.secret{color:#fff}
.chat-name span.cname{overflow:hidden;text-overflow:ellipsis}
.sec-ic{color:var(--secret);flex-shrink:0;display:inline-flex}
.chat-time{font-size:12px;color:var(--dim);flex-shrink:0;display:flex;align-items:center;gap:3px}
.chat-preview{color:var(--dim);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;flex:1;min-width:0}
.pv-name{color:var(--text)}.pv-draft{color:var(--danger)}
.badge{background:var(--accent);color:#fff;font-size:12px;font-weight:600;min-width:22px;height:22px;border-radius:11px;display:flex;align-items:center;justify-content:center;padding:0 7px;flex-shrink:0}
.badge.muted{background:#8a96a3}
.pin-ic,.mute-ic{color:var(--dim);flex-shrink:0;display:inline-flex}
.empty-list{padding:40px 16px;color:var(--dim);text-align:center;line-height:1.6}
.main{flex:1;display:flex;flex-direction:column;position:relative;background:var(--wall);min-width:0}
#chat-area{flex:1;display:flex;flex-direction:column;position:relative;min-height:0}
.top{display:flex;align-items:center;background:var(--panel);border-bottom:1px solid var(--line);padding:0 8px;height:56px;flex-shrink:0;gap:2px}
.back{display:none}
#hdr{flex:1;display:flex;align-items:center;gap:12px;min-width:0;cursor:pointer;padding:0 8px;height:100%}
.hdr-text{min-width:0}
.peer-name{font-weight:600;font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;display:flex;align-items:center;gap:5px}
.peer-name.secret{color:var(--secret)}
.peer-status{font-size:13px;color:var(--dim)}.peer-status.online{color:var(--link)}
#nochat{flex:1;display:none;align-items:center;justify-content:center}
#nochat span{background:rgba(0,0,0,.28);color:#fff;padding:6px 14px;border-radius:14px}
body.no-chat #nochat{display:flex}body.no-chat #chat-area{display:none}
.bar{display:none;align-items:center;gap:10px;padding:5px 10px 5px 14px;background:var(--panel);border-bottom:1px solid var(--line);flex-shrink:0}
.bar.show{display:flex}
.bar-line{width:2px;align-self:stretch;background:var(--accent);border-radius:1px}
.bar-body{flex:1;min-width:0;cursor:pointer}
.bar-title{font-size:13px;color:var(--link);font-weight:600}
.bar-text{font-size:13px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#sinp{flex:1;background:var(--field);border:none;border-radius:16px;padding:8px 14px;color:var(--text);outline:none;font-size:14px}
#scount{color:var(--dim);font-size:13px;min-width:56px;text-align:center}
.messages{flex:1;overflow-y:auto;padding:10px max(14px,calc(50% - 380px)) 8px;display:flex;flex-direction:column}
.date-sep{align-self:center;font-size:13px;font-weight:500;color:#fff;background:rgba(0,0,0,.32);padding:3px 10px;border-radius:12px;margin:8px 0;position:sticky;top:4px;z-index:2}
body.light .date-sep{background:rgba(0,0,0,.2)}
.unread-sep{align-self:stretch;text-align:center;font-size:13px;color:var(--dim);background:var(--panel);margin:8px 0;padding:4px 0;border-radius:6px}
.row{display:flex;flex-direction:column;margin-top:2px}
.row.gap{margin-top:8px}
.row.out{align-items:flex-end}.row.in{align-items:flex-start}.row.sys{align-items:center}
.sys-msg{font-size:12px;color:#fff;background:rgba(0,0,0,.32);padding:4px 12px;border-radius:12px;margin:6px 0;text-align:center;max-width:85%}
.message{position:relative;max-width:min(480px,80%);min-width:74px;padding:6px 10px 6px;border-radius:var(--radius);line-height:1.35;overflow-wrap:anywhere;box-shadow:0 1px 1px rgba(0,0,0,.15);display:flex;flex-direction:column;gap:3px}
.message.in{background:var(--in)}.message.out{background:var(--out)}
.message.in.tail{border-bottom-left-radius:4px}.message.out.tail{border-bottom-right-radius:4px}
.message.flash{animation:fl 1.6s}
@keyframes fl{0%,60%{box-shadow:0 0 0 999px var(--sel) inset}100%{box-shadow:0 1px 1px rgba(0,0,0,.15)}}
.text{white-space:pre-wrap;display:block}
.text a{color:var(--link)}
.out .text a{color:inherit;text-decoration:underline}
.text code{font-family:Consolas,"Courier New",monospace;font-size:.92em;background:rgba(127,127,127,.18);padding:1px 4px;border-radius:4px}
.text pre{font-family:Consolas,"Courier New",monospace;font-size:.9em;background:rgba(127,127,127,.15);padding:6px 8px;border-radius:6px;margin:2px 0;white-space:pre-wrap;border-left:3px solid var(--link)}
.spoiler{background:var(--dim);color:transparent;border-radius:3px;cursor:pointer}
.spoiler a{color:transparent}
.spoiler.shown{background:transparent;color:inherit;cursor:text}
.meta{align-self:flex-end;font-size:11.5px;display:flex;align-items:center;gap:4px;user-select:none;white-space:nowrap;margin-top:1px}
.in .meta{color:var(--meta-in)}.out .meta{color:var(--meta-out)}
.tick{color:var(--tick)}.tick.err{color:var(--danger)}
.ttl-badge{color:var(--secret);font-weight:600;font-size:11px;display:inline-flex;align-items:center;gap:2px;background:rgba(79,174,78,.14);padding:0 5px;border-radius:6px}
.meta .via{opacity:.85;font-size:11px;font-weight:600}
.sender{font-weight:600;font-size:13px;display:flex;align-items:center;gap:4px}
.sc0{color:#fc5c51}.sc1{color:#fa790f}.sc2{color:#895dd5}.sc3{color:#0fb297}.sc4{color:#00a0b5}.sc5{color:#3ca5ec}.sc6{color:#d54fa2}
.fwd{font-size:13px;color:var(--link)}
.out .fwd{color:var(--meta-out)}
.reply-quote{display:flex;flex-direction:column;border-left:3px solid var(--link);background:rgba(127,160,200,.13);padding:3px 8px;border-radius:4px;cursor:pointer;font-size:13px;min-width:0}
.reply-quote b{color:var(--link);font-weight:600}
.out .reply-quote{border-color:var(--meta-out)}.out .reply-quote b{color:var(--meta-out)}
.reply-quote span{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.photo{display:block;max-width:100%;max-height:360px;border-radius:10px;cursor:pointer;min-width:120px}
.file{display:flex;align-items:center;gap:10px;cursor:pointer;padding:2px 0;min-width:200px}
.file-ic{width:44px;height:44px;border-radius:50%;background:var(--accent);color:#fff;display:flex;align-items:center;justify-content:center;flex-shrink:0}
.file-name{font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:260px}
.file-size{font-size:12px;color:var(--meta-in)}.out .file-size{color:var(--meta-out)}
.reacts{display:flex;flex-wrap:wrap;gap:4px}
.react{background:rgba(127,160,200,.22);border-radius:12px;padding:2px 8px;font-size:13px;cursor:pointer;user-select:none}
.react.mine{background:var(--accent);color:#fff}
.message.jumbo{background:transparent;box-shadow:none;font-size:46px;line-height:1.15;padding:0 4px}
.message.jumbo .meta{background:rgba(0,0,0,.32);color:#fff;border-radius:10px;padding:1px 6px}
.message.jumbo .meta .tick{color:#fff}
.empty-chat{margin:auto;background:rgba(0,0,0,.28);color:#fff;padding:14px 20px;border-radius:16px;text-align:center;line-height:1.5;max-width:380px}
.scroll-btn{position:absolute;right:20px;bottom:84px;width:46px;height:46px;border-radius:50%;border:none;background:var(--panel);color:var(--dim);cursor:pointer;box-shadow:var(--shadow);display:none;align-items:center;justify-content:center;z-index:6}
.scroll-btn.show{display:flex}
.compose{background:var(--panel);border-top:1px solid var(--line);flex-shrink:0}
.compose .bar{border-bottom:none;padding-top:7px}
.input-row{display:flex;align-items:flex-end;gap:2px;padding:4px 8px;position:relative}
#inp{flex:1;background:transparent;border:none;color:var(--text);font-size:15px;font-family:inherit;outline:none;resize:none;line-height:1.4;max-height:200px;padding:10px 6px;overflow-y:auto}
#inp::placeholder{color:var(--dim)}
.ttl-pill{position:absolute;top:2px;right:2px;background:var(--secret);color:#fff;font-size:9px;font-weight:700;padding:1px 4px;border-radius:6px;line-height:1.1}
.emoji-picker{display:none;position:absolute;bottom:56px;right:10px;background:var(--panel2);border-radius:12px;box-shadow:var(--shadow);padding:8px;z-index:30;width:330px;max-height:260px;overflow-y:auto}
.emoji-picker.open{display:grid;grid-template-columns:repeat(8,1fr);gap:2px}
.emoji-picker button{background:transparent;border:none;font-size:22px;cursor:pointer;padding:4px;border-radius:6px}
.emoji-picker button:hover{background:var(--hover)}
.call-overlay{display:none;position:fixed;inset:0;background:radial-gradient(circle at 50% 30%,#1d3b59 0%,#0b131c 75%);z-index:420;align-items:center;justify-content:center;flex-direction:column;color:#fff;user-select:none}
.call-overlay.show{display:flex}
.skype-ring-wrap{position:relative;width:150px;height:150px;display:flex;align-items:center;justify-content:center;margin-bottom:22px}
.skype-ring{position:absolute;width:96px;height:96px;border-radius:50%;border:2.5px solid rgba(0,175,240,.65);animation:skypePulse 2.1s infinite cubic-bezier(.21,.53,.56,.8)}
.skype-ring.r2{animation-delay:.7s}
.skype-ring.r3{animation-delay:1.4s}
.call-overlay.muted-state .skype-ring{border-color:rgba(236,57,66,.45)}
@keyframes skypePulse{0%{transform:scale(.95);opacity:.9}100%{transform:scale(1.65);opacity:0}}
.call-peer-name{font-size:24px;font-weight:700;display:flex;align-items:center;gap:7px;margin-bottom:6px}
.call-sub{font-size:14px;color:rgba(255,255,255,.78);margin-bottom:34px}
.call-controls{display:flex;align-items:center;gap:22px}
.cbtn{width:58px;height:58px;border-radius:50%;border:none;cursor:pointer;display:flex;align-items:center;justify-content:center;color:#fff;transition:transform .12s,filter .15s;box-shadow:0 8px 24px rgba(0,0,0,.35)}
.cbtn:hover{transform:scale(1.06);filter:brightness(1.08)}
.cbtn.mic{background:#2a3d52}
.cbtn.mic.muted{background:#ec3942}
.cbtn.accept{background:#29b647}
.cbtn.hangup{background:#ec3942}
/* ====== Регистрация / Авторизация: адаптивная форма ====== */
.auth-screen{display:none;position:fixed;inset:0;background:var(--bg);z-index:480;
  align-items:flex-start;justify-content:center;padding:16px;overflow-y:auto}
.auth-screen.show{display:flex}
.auth-box{background:var(--panel);border:1px solid var(--line);border-radius:16px;
  padding:22px 24px;width:100%;max-width:400px;box-shadow:var(--shadow);margin:auto}
.auth-box h2{font-size:19px;margin-bottom:6px}
.auth-box p{color:var(--dim);font-size:13px;margin-bottom:14px;line-height:1.45}
.auth-box label{display:flex;flex-direction:column;gap:5px;font-size:13px;color:var(--dim);margin-bottom:12px}
.auth-box input{background:var(--field);border:1px solid var(--line);color:var(--text);
  padding:10px 12px;border-radius:9px;font-size:14px;outline:none;width:100%}
.auth-box input:focus{border-color:var(--accent)}
.auth-err{color:var(--danger);font-size:13px;min-height:18px;margin-bottom:10px;word-break:break-word}
.auth-btn{width:100%;padding:11px 14px;border:none;border-radius:9px;background:var(--accent);
  color:#fff;font-size:15px;font-weight:600;cursor:pointer}
.auth-btn:hover{filter:brightness(1.08)}
.row-2{display:grid;grid-template-columns:1fr 1fr;gap:10px}
.modal-overlay{display:none;position:fixed;inset:0;background:rgba(0,0,0,.55);z-index:100;align-items:center;justify-content:center;backdrop-filter:blur(2px)}
.modal-overlay.show{display:flex}
.modal-box{background:var(--panel);border-radius:14px;padding:20px 24px;min-width:340px;max-width:540px;max-height:86vh;overflow-y:auto;box-shadow:var(--shadow);color:var(--text)}
.modal-title{font-size:17px;font-weight:600;margin-bottom:12px;display:flex;align-items:center;justify-content:space-between;gap:8px}
.modal-body{color:var(--text);white-space:pre-wrap;margin-bottom:16px;line-height:1.5;font-size:14px}
.modal-input-row{margin-bottom:16px}
.modal-input-row textarea{width:100%;background:var(--field);border:1px solid var(--line);color:var(--text);border-radius:8px;padding:9px 12px;font-family:inherit;font-size:14px;resize:vertical;min-height:40px;max-height:200px;outline:none}
.modal-input-row textarea:focus{border-color:var(--accent)}
.modal-actions{display:flex;gap:8px;justify-content:flex-end;flex-wrap:wrap;margin-top:12px}
.modal-actions button,.settings-content button,.profile-card button,.grp-card button{padding:8px 14px;border:none;border-radius:8px;cursor:pointer;font-size:14px;font-family:inherit;display:inline-flex;align-items:center;gap:6px}
.modal-actions .btn-primary,.settings-content .btn-primary,.profile-card .btn-primary,.grp-card .btn-primary{background:var(--accent);color:#fff}
.modal-actions .btn-secondary,.settings-content .btn-secondary,.profile-card .btn-secondary,.grp-card .btn-secondary{background:var(--field);color:var(--text);border:1px solid var(--line)}
.modal-actions .btn-danger,.settings-content .btn-danger,.profile-card .btn-danger,.grp-card .btn-danger{background:var(--danger);color:#fff}
.ctx-menu{display:none;position:fixed;background:var(--panel2);border-radius:10px;box-shadow:var(--shadow);padding:6px 0;min-width:220px;max-width:290px;z-index:200;color:var(--text)}
.ctx-menu.show{display:block}
.ctx-menu .ctx-item{padding:8px 16px;cursor:pointer;font-size:14px;display:flex;align-items:center;gap:10px}
.ctx-menu .ctx-item:hover{background:var(--hover)}
.ctx-menu .ctx-sep{height:1px;background:var(--line);margin:4px 0}
.ctx-menu .ctx-reactions{display:flex;gap:2px;padding:6px 10px;flex-wrap:wrap}
.ctx-menu .ctx-reactions button{background:transparent;border:none;font-size:20px;cursor:pointer;padding:4px 6px;border-radius:6px}
.settings-box{min-width:560px;max-width:720px;max-height:84vh;display:flex;flex-direction:column;padding:16px 0 16px 24px;overflow:hidden}
.settings-box .modal-title{padding-right:24px}
.settings-tabs{display:flex;gap:4px;border-bottom:1px solid var(--line);margin-bottom:12px;overflow-x:auto;padding:0 24px 8px 0}
.stab-btn{background:transparent;border:none;color:var(--dim);padding:8px 12px;cursor:pointer;border-radius:8px;font-size:13px;white-space:nowrap;font-family:inherit;display:inline-flex;align-items:center;gap:6px}
.stab-btn:hover{background:var(--hover);color:var(--text)}
.stab-btn.active{background:var(--accent);color:#fff}
.settings-content{flex:1;overflow-y:auto;padding:4px 24px 4px 0;min-height:220px}
.settings-content .stab{display:flex;flex-direction:column;gap:12px}
.settings-content label,.grp-card label{display:flex;flex-direction:column;gap:4px;color:var(--dim);font-size:13px}
.settings-content label>input[type="text"],.settings-content label>input[type="password"],.settings-content label>input[type="number"],
.settings-content label>select,.settings-content label>textarea,
.grp-card input[type="text"],.grp-card textarea,.grp-card select{
background:var(--field);border:1px solid var(--line);color:var(--text);padding:8px 10px;border-radius:8px;
font-size:14px;font-family:inherit;outline:none;width:100%}
.settings-content .chk,.grp-card .chk{flex-direction:row;align-items:center;gap:8px;color:var(--text);font-size:14px;cursor:pointer;padding:4px 0}
.settings-content .chk input,.grp-card .chk input{margin:0;width:16px;height:16px;flex-shrink:0}
.settings-content .hint,.grp-card .hint{color:var(--dim);font-size:13px;line-height:1.5}
.profile-card,.grp-card{display:flex;flex-direction:column;gap:14px}
.profile-hero{display:flex;align-items:center;gap:16px;padding-bottom:14px;border-bottom:1px solid var(--line)}
.profile-hero-info{min-width:0;flex:1}
.profile-hero-name{font-size:19px;font-weight:700;display:flex;align-items:center;gap:6px}
.profile-hero-sub{font-size:13px;color:var(--dim);margin-top:2px}
.profile-rows{display:flex;flex-direction:column;gap:10px}
.prow{background:var(--field);padding:10px 14px;border-radius:10px}
.prow-lbl{font-size:12px;color:var(--dim);margin-bottom:2px}
.prow-val{font-size:14px;color:var(--text);word-break:break-word}
.prow-val.link{color:var(--link)}
.grp-section{background:var(--field);border-radius:10px;padding:12px 14px;display:flex;flex-direction:column;gap:8px}
.grp-sec-title{font-size:13px;font-weight:600;color:var(--link);text-transform:uppercase;letter-spacing:.3px}
.member-list{display:flex;flex-direction:column;gap:6px;max-height:210px;overflow-y:auto}
.member-row{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:6px 8px;border-radius:8px;background:var(--panel)}
.member-info{display:flex;align-items:center;gap:8px;min-width:0}
.member-role{font-size:11px;padding:2px 6px;border-radius:6px;background:rgba(82,136,193,.22);color:var(--link);font-weight:600}
.member-role.owner{background:rgba(79,174,78,.22);color:var(--secret)}
.member-btns{display:flex;gap:4px;flex-shrink:0}
.member-btns button{padding:4px 8px;font-size:12px}
.inline-add{display:flex;gap:8px}
.inline-add input{flex:1}
.contacts-list{max-height:50vh;overflow-y:auto;margin-bottom:12px;display:flex;flex-direction:column;gap:4px;min-width:380px}
.contact-item{display:flex;align-items:center;gap:8px;padding:8px 10px;border-radius:8px}
.contact-item:hover{background:var(--hover)}
.contact-item .contact-name{flex:1;font-size:14px;display:flex;align-items:center;gap:5px}
.contact-item button{background:var(--field);color:var(--text);border:1px solid var(--line);padding:5px 10px;border-radius:6px;cursor:pointer;font-size:12.5px;display:inline-flex;align-items:center;gap:4px}
.contact-item button:hover{background:var(--accent);color:#fff;border-color:var(--accent)}
.lock-screen{display:none;position:fixed;inset:0;background:var(--bg);z-index:500;align-items:center;justify-content:center;flex-direction:column;gap:14px;padding:16px;overflow-y:auto}
.lock-screen.show{display:flex}
.lock-box{background:var(--panel);padding:28px 32px;border-radius:16px;box-shadow:var(--shadow);text-align:center;min-width:280px;max-width:400px;width:100%}
.lock-box h2{font-size:18px;margin:10px 0 6px}
.lock-box p{color:var(--dim);font-size:13px;margin-bottom:14px}
.lock-box input{width:100%;background:var(--field);border:1px solid var(--line);color:var(--text);padding:10px 14px;border-radius:10px;font-size:16px;text-align:center;outline:none;margin-bottom:10px}
.lock-err{color:var(--danger);font-size:13px;min-height:18px;margin-bottom:6px}
body.wall-1{--wall:linear-gradient(135deg,#667eea 0%,#764ba2 100%)}
body.compact .message{padding:4px 8px 5px}
body.compact .row.gap{margin-top:4px}
body.compact .chat-item{padding:5px 8px}
body.compact .avatar{width:46px;height:46px;font-size:17px}
body.compact .avatar.sm{width:38px;height:38px;font-size:15px}
/* ====== Адаптив для формы регистрации ====== */
@media (max-width:700px){
  .sidebar{width:100%;border:none}
  .main{display:none}
  body.chat-open .sidebar{display:none}
  body.chat-open .main{display:flex}
  .back{display:flex}
  .message{max-width:88%}
  .settings-box,.modal-box{min-width:auto;width:calc(100vw - 24px)}
  .row-2{grid-template-columns:1fr}
  .auth-box{padding:18px 18px;max-width:100%}
  .auth-box h2{font-size:18px}
  .lock-box{padding:22px 20px}
}
@media (max-height:640px){
  .auth-box{padding:16px 18px}
  .auth-box label{margin-bottom:8px}
  .auth-box h2{font-size:17px;margin-bottom:4px}
  .auth-box p{margin-bottom:10px}
}
</style></head>
<body class="no-chat">
<!-- Экран регистрации / авторизации -->
<div class="auth-screen" id="auth-screen">
<div class="auth-box" id="auth-register-box" style="display:none">
<h2>Регистрация</h2>
<p>Создайте профиль, чтобы войти в мессенджер.</p>
<label>Ник (3–24 символа: a-z, 0-9, _)
<input type="text" id="reg-nick" placeholder="alex_dev">
</label>
<div class="row-2">
<label>Имя
<input type="text" id="reg-first" placeholder="Алексей">
</label>
<label>Фамилия
<input type="text" id="reg-last" placeholder="Смирнов">
</label>
</div>
<label>Пароль (минимум 4 символа)
<input type="password" id="reg-pass" placeholder="••••">
</label>
<div class="auth-err" id="reg-err"></div>
<button class="auth-btn" onclick="submitRegister()">Зарегистрироваться</button>
</div>
<div class="auth-box" id="auth-login-box" style="display:none">
<h2>Вход</h2>
<p id="login-hint">Введите пароль для входа.</p>
<label>Ник
<input type="text" id="login-nick" readonly>
</label>
<label>Пароль
<input type="password" id="login-pass" placeholder="Введите пароль">
</label>
<div class="auth-err" id="login-err"></div>
<button class="auth-btn" onclick="submitLogin()">Войти</button>
</div>
</div>
<!-- Экран блокировки -->
<div class="lock-screen" id="lock-screen">
<div class="lock-box">
<div style="display:flex;justify-content:center;color:var(--accent)">%%LOCK%%</div>
<h2>Мессенджер заблокирован</h2>
<p>Введите код-пароль конфиденциальности</p>
<input type="password" id="lock-inp" placeholder="Код-пароль">
<div class="lock-err" id="lock-err"></div>
<button class="btn-primary" style="width:100%;padding:10px;border:none;border-radius:10px;background:var(--accent);color:#fff;font-size:15px;cursor:pointer" onclick="submitUnlock()">Разблокировать</button>
</div>
</div>
<!-- Оверлей звонка -->
<div class="call-overlay" id="call-overlay">
<div class="skype-ring-wrap">
<div class="skype-ring"></div>
<div class="skype-ring r2"></div>
<div class="skype-ring r3"></div>
<div id="call-avatar"></div>
</div>
<div class="call-peer-name" id="call-peer-name"></div>
<div class="call-sub" id="call-sub">Соединение...</div>
<div class="call-controls" id="call-controls"></div>
</div>
<div class="app">
<aside class="sidebar">
<div class="side-head">
<button class="ibtn" id="burger" title="Меню">%%MENU%%</button>
<div class="menu" id="menu">
<div class="me" id="me" data-act="my_profile" title="Открыть мой профиль"></div>
<div data-act="my_profile"><span class="mi">%%USER%%</span>Мой профиль</div>
<div data-act="newchat"><span class="mi">%%CHAT_PLUS%%</span>Новый чат</div>
<div data-act="newsecret"><span class="mi">%%LOCK%%</span>Новый секретный чат</div>
<div data-act="newgroup"><span class="mi">%%USERS%%</span>Создать группу</div>
<div data-act="newchannel"><span class="mi">%%CHANNEL%%</span>Создать канал</div>
<div data-act="contacts"><span class="mi">%%USER%%</span>Контакты</div>
<div data-act="saved"><span class="mi">%%BOOKMARK%%</span>Избранное</div>
<div data-act="lan_peers"><span class="mi">%%LAN%%</span>Локальная сеть (LAN)</div>
<div data-act="toggle_ble"><span class="mi">%%BLE%%</span><span id="ble-label">Bluetooth</span></div>
<div data-act="ble_nearby"><span class="mi">%%RADAR%%</span>Рядом (Bluetooth)</div>
<div data-act="theme"><span class="mi">%%MOON%%</span><span id="theme-label">Ночной режим</span></div>
<div data-act="lock_now" id="menu-lock-btn" style="display:none"><span class="mi">%%LOCK%%</span>Заблокировать экран</div>
<div data-act="settings"><span class="mi">%%GEAR%%</span>Настройки</div>
<div data-act="logout"><span class="mi">%%LOGOUT%%</span>Выйти из аккаунта</div>
<div data-act="about"><span class="mi">%%INFO%%</span>Возможности</div>
</div>
<div class="search-wrap" id="swrap">%%SEARCH%%<input id="search" placeholder="Поиск: люди, чаты, каналы, сообщения"><button class="clear" id="sclear" title="Очистить">%%CLOSE%%</button></div>
</div>
<div class="chat-list" id="chat-list"></div>
</aside>
<main class="main">
<div id="chat-area">
<div class="top">
<button class="ibtn back" data-act="back" title="Назад">%%BACK%%</button>
<div id="hdr" data-act="info"></div>
<button class="ibtn" id="callbtn" data-act="start_call" title="Позвонить">%%CALL%%</button>
<button class="ibtn" id="micquickbtn" data-act="toggle_mic" title="Микрофон">%%MIC_ON%%</button>
<button class="ibtn" id="ttlbtn" data-act="secret_ttl" title="Таймер самоуничтожения" style="display:none">%%TIMER%%<span class="ttl-pill" id="ttlpill"></span></button>
<button class="ibtn" id="sbtn" title="Поиск (Ctrl+F)">%%SEARCH%%</button>
<button class="ibtn" data-act="chat_menu" title="Ещё">%%DOTS%%</button>
</div>
<div class="bar" id="sbar"><input id="sinp" placeholder="Поиск по сообщениям"><span id="scount"></span>
<button class="ibtn" id="sup" title="Раньше">%%UP%%</button><button class="ibtn" id="sdown" title="Позже">%%DOWN%%</button>
<button class="ibtn" id="sclose" title="Закрыть">%%CLOSE%%</button></div>
<div class="bar" id="pbar"><div class="bar-line"></div><div class="bar-body" id="pbody"><div class="bar-title">Закреплённое сообщение</div><div class="bar-text" id="ptext"></div></div>
<button class="ibtn" data-act="unpin" title="Открепить">%%CLOSE%%</button></div>
<div class="messages" id="msgs"></div>
<button class="scroll-btn" id="sdbtn" title="Вниз">%%DOWN%%</button>
<div class="compose">
<div class="bar" id="rbar"><span class="ibtn send" id="ricon"></span><div class="bar-line"></div>
<div class="bar-body" id="rbody"><div class="bar-title" id="rtitle"></div><div class="bar-text" id="rtext"></div></div>
<button class="ibtn" data-act="cancel" title="Отмена (Esc)">%%CLOSE%%</button></div>
<div class="input-row">
<button class="ibtn" data-act="attach" title="Прикрепить файл">%%CLIP%%</button>
<textarea id="inp" rows="1" placeholder="Написать сообщение..."></textarea>
<button class="ibtn" id="ebtn" title="Эмодзи">%%SMILE%%</button>
<button class="ibtn send" id="send" title="Отправить (Enter)">%%SEND%%</button>
<div class="emoji-picker" id="emoji">%%EMOJIS%%</div>
</div>
</div>
</div>
<div id="nochat"><span>Выберите чат или начните поиск</span></div>
</main>
</div>
<div class="modal-overlay" id="modal">
<div class="modal-box">
<div class="modal-title" id="modal-title"></div>
<div class="modal-body" id="modal-body"></div>
<div class="modal-input-row" id="modal-input-row" style="display:none">
<textarea id="modal-input" rows="1"></textarea>
</div>
<div class="modal-actions" id="modal-actions"></div>
</div>
</div>
<div class="modal-overlay" id="profile-modal">
<div class="modal-box" style="min-width:420px;max-width:500px">
<div class="modal-title">
<span id="prof-modal-title">Профиль</span>
<button class="ibtn" style="width:32px;height:32px" onclick="$('profile-modal').classList.remove('show')">%%CLOSE%%</button>
</div>
<div id="prof-modal-body"></div>
</div>
</div>
<div class="modal-overlay" id="group-modal">
<div class="modal-box" style="min-width:480px;max-width:600px">
<div class="modal-title">
<span>Управление чатом</span>
<button class="ibtn" style="width:32px;height:32px" onclick="$('group-modal').classList.remove('show')">%%CLOSE%%</button>
</div>
<div id="group-modal-body"></div>
</div>
</div>
<div class="modal-overlay" id="settings-modal">
<div class="modal-box settings-box">
<div class="modal-title">Настройки</div>
<div class="settings-tabs">
<button class="stab-btn active" data-stab="profile">%%USER%% Профиль</button>
<button class="stab-btn" data-stab="privacy">%%LOCK%% Конфиденциальность</button>
<button class="stab-btn" data-stab="appearance">%%SUN%% Вид</button>
<button class="stab-btn" data-stab="behavior">%%GEAR%% Поведение</button>
<button class="stab-btn" data-stab="advanced">%%FILE%% Данные</button>
</div>
<div class="settings-content" id="settings-content">
<div class="stab" data-stab="profile">
<div class="row-2">
<label>Имя
<input type="text" data-key="first_name" placeholder="Иван">
</label>
<label>Фамилия
<input type="text" data-key="last_name" placeholder="Иванов">
</label>
</div>
<label>Ник (закреплён за аккаунтом)
<input type="text" data-key="username" readonly placeholder="ivan_dev">
</label>
<label>О себе
<textarea data-key="user_bio" rows="2" placeholder="Несколько слов о себе..."></textarea>
</label>
</div>
<div class="stab" data-stab="privacy" style="display:none">
<label>Кто видит время последнего захода
<select data-key="priv_last_seen">
<option value="all">Все</option>
<option value="contacts">Мои контакты</option>
<option value="nobody">Никто</option>
</select>
</label>
<label>Кто видит фото и данные профиля
<select data-key="priv_profile">
<option value="all">Все</option>
<option value="contacts">Мои контакты</option>
<option value="nobody">Никто</option>
</select>
</label>
<label>Кто может добавлять в группы
<select data-key="priv_groups">
<option value="all">Все</option>
<option value="contacts">Только контакты</option>
</select>
</label>
<label>Код-пароль блокировки (пусто — выкл.)
<input type="password" data-key="passcode" placeholder="••••">
</label>
<label class="chk"><input type="checkbox" data-key="secret_default_self_destruct">Таймер (1 мин) по умолчанию в новых секретных чатах</label>
<div>
<div style="font-size:13px;color:var(--dim);margin-bottom:6px">Чёрный список (<span id="blocked-count">0</span>):</div>
<div id="blocked-list" style="display:flex;flex-wrap:wrap;gap:6px"></div>
</div>
</div>
<div class="stab" data-stab="appearance" style="display:none">
<label>Тема
<select data-key="user_theme">
<option value="dark">Тёмная</option>
<option value="light">Светлая</option>
</select>
</label>
<label>Цвет акцента
<select data-key="accent_color">
<option value="#5288c1">Синий</option>
<option value="#4fae4e">Зелёный</option>
<option value="#d6714b">Оранжевый</option>
<option value="#c14b9a">Розовый</option>
<option value="#8a5fd6">Фиолетовый</option>
<option value="#4bb5c1">Бирюзовый</option>
</select>
</label>
<label>Размер шрифта
<select data-key="font_size">
<option value="sm">Мелкий</option>
<option value="md">Средний</option>
<option value="lg">Крупный</option>
</select>
</label>
<label>Обои чата
<select data-key="wallpaper">
<option value="0">По умолчанию</option>
<option value="1">Градиент</option>
</select>
</label>
<label>Скругление пузырей
<select data-key="bubble_radius">
<option value="sm">Малое</option>
<option value="md">Среднее</option>
<option value="lg">Большое</option>
</select>
</label>
<label class="chk"><input type="checkbox" data-key="compact_mode">Компактный режим</label>
</div>
<div class="stab" data-stab="behavior" style="display:none">
<label class="chk"><input type="checkbox" data-key="send_on_enter">Отправка по Enter (Ctrl+Enter — перенос)</label>
<label class="chk"><input type="checkbox" data-key="save_drafts">Сохранять черновики</label>
<label class="chk"><input type="checkbox" data-key="notify_on">Показывать уведомления</label>
<label class="chk"><input type="checkbox" data-key="notify_sound">Звук уведомлений</label>
</div>
<div class="stab" data-stab="advanced" style="display:none">
<p class="hint">Папка с данными:<br><b id="data-dir-path"></b></p>
<button class="btn-secondary" onclick="enqueue('export_data',{})">%%FILE%% Экспортировать JSON</button>
<button class="btn-secondary" onclick="enqueue('open_data_dir',{})">%%FILE%% Открыть папку</button>
<button class="btn-danger" onclick="enqueue('clear_all_data',{})">%%TRASH%% Удалить все чаты</button>
</div>
</div>
<div class="modal-actions" style="padding-right:24px">
<button class="btn-secondary" onclick="document.getElementById('settings-modal').classList.remove('show')">Отмена</button>
<button class="btn-primary" onclick="saveSettings()">Сохранить</button>
</div>
</div>
</div>
<div class="modal-overlay" id="contacts-modal">
<div class="modal-box">
<div class="modal-title">Контакты</div>
<div class="contacts-list" id="contacts-list"></div>
<div class="modal-actions">
<button class="btn-secondary" id="contact-add-btn">%%PLUS%% Добавить контакт</button>
<button class="btn-secondary" onclick="document.getElementById('contacts-modal').classList.remove('show')">Закрыть</button>
</div>
</div>
</div>
<div class="ctx-menu" id="ctx"></div>
<script>%%QWEBCHANNEL%%</script>
<script>
var CUR='',BR=null,PENDING=[],DT=null,STICK=true,SR=[],SI=-1,SETTINGS={},APP_LOCKED=false;
var MIC_SVG_ON = '%%MIC_ON%%', MIC_SVG_OFF = '%%MIC_OFF%%', CALL_END_SVG = '%%CALL_END%%', CALL_SVG = '%%CALL%%';
function $(id){return document.getElementById(id);}
function esc(s){var d=document.createElement('div');d.textContent=String(s==null?'':s);return d.innerHTML;}
new QWebChannel(qt.webChannelTransport,function(ch){BR=ch.objects.bridge;
PENDING.forEach(function(p){BR.act(p[0],p[1]);});PENDING=[];BR.act('ready','{}');});
function enqueue(cmd,data){var p=JSON.stringify(data||{});if(BR)BR.act(cmd,p);else PENDING.push([cmd,p]);}
function flushDraft(){if(DT){clearTimeout(DT);DT=null;enqueue('draft',{cid:CUR,text:$('inp').value});}}
function act(cmd,data){if(cmd!=='draft')flushDraft();enqueue(cmd,data);}
function autoGrow(){var I=$('inp');I.style.height='auto';I.style.height=Math.min(I.scrollHeight,200)+'px';}
function onInput(){autoGrow();if(DT)clearTimeout(DT);DT=setTimeout(function(){DT=null;enqueue('draft',{cid:CUR,text:$('inp').value});},500);}
function sendMsg(){var I=$('inp'),t=I.value;if(!t.trim())return;if(DT){clearTimeout(DT);DT=null;}
I.value='';autoGrow();enqueue('send',{text:t});}
function insertEmoji(e){var I=$('inp');
var s=typeof I.selectionStart==='number'?I.selectionStart:I.value.length;
var t=typeof I.selectionEnd==='number'?I.selectionEnd:s;
I.value=I.value.slice(0,s)+e+I.value.slice(t);I.selectionStart=I.selectionEnd=s+e.length;I.focus();onInput();}
function runSidebarSearch(){
var q=$('search').value.trim().toLowerCase();
$('swrap').classList.toggle('has',!!q);
if(!q){$('chat-list').innerHTML=window._SIDEBAR_HTML||'';return;}
enqueue('global_search',{q:q});
}
function renderGlobalSearch(res){
var html='';
if(res.chats && res.chats.length){
html+='<div class="search-sec">Чаты и пользователи</div>';
res.chats.forEach(function(c){
html+='<div class="chat-item" data-cid="'+esc(c.cid)+'">'+c.avatar+'<div class="chat-info"><div class="chat-row"><div class="chat-name"><span class="cname">'+esc(c.name)+'</span>'+(c.verified?IG_BADGE:'')+'</div></div><div class="chat-preview">'+esc(c.sub||'')+'</div></div></div>';
});
}
if(res.groups && res.groups.length){
html+='<div class="search-sec">Публичные группы</div>';
res.groups.forEach(function(g){
html+='<div class="chat-item" data-cid="'+esc(g.cid)+'">'+g.avatar+'<div class="chat-info"><div class="chat-row"><div class="chat-name"><span class="cname">'+esc(g.name)+'</span></div></div><div class="chat-preview">'+esc(g.sub||'Публичная группа')+'</div></div></div>';
});
}
if(res.channels && res.channels.length){
html+='<div class="search-sec">Каналы</div>';
res.channels.forEach(function(ch){
html+='<div class="chat-item" data-cid="'+esc(ch.cid)+'">'+ch.avatar+'<div class="chat-info"><div class="chat-row"><div class="chat-name"><span class="cname">'+esc(ch.name)+'</span></div></div><div class="chat-preview">'+esc(ch.sub||'Канал')+'</div></div></div>';
});
}
if(res.messages && res.messages.length){
html+='<div class="search-sec">Сообщения</div>';
res.messages.forEach(function(m){
html+='<div class="chat-item" onclick="enqueue(\'jump_search\',{cid:\''+esc(m.cid)+'\',mid:'+m.mid+'})"><div class="chat-info"><div class="chat-row"><div class="chat-name"><span class="cname">'+esc(m.chat_name)+'</span></div><div class="chat-time">'+esc(m.time||'')+'</div></div><div class="chat-preview">'+esc(m.text)+'</div></div></div>';
});
}
if(!html)html='<div class="empty-list">Ничего не найдено</div>';
$('chat-list').innerHTML=html;
}
var IG_BADGE = '%%IG_BADGE%%';
function atBottom(M){return M.scrollHeight-M.scrollTop-M.clientHeight<80;}
function updBtn(){var M=$('msgs');$('sdbtn').classList.toggle('show',!atBottom(M));}
function toBottom(){var M=$('msgs');M.scrollTop=M.scrollHeight;STICK=true;updBtn();}
function imgLoaded(){if(STICK)toBottom();}
function jump(mid){var el=document.querySelector('.message[data-mid="'+mid+'"]');if(!el)return;
STICK=false;el.scrollIntoView({block:'center'});el.classList.remove('flash');void el.offsetWidth;el.classList.add('flash');}
function setBar(id,on){$(id).classList.toggle('show',!!on);}
function openSearch(){if(!CUR)return;setBar('sbar',1);var S=$('sinp');S.focus();S.select();}
function closeSearch(){setBar('sbar',0);$('sinp').value='';SR=[];SI=-1;$('scount').textContent='';}
function runSearch(noJump){var q=$('sinp').value.trim().toLowerCase();SR=[];
if(q)document.querySelectorAll('#msgs .message').forEach(function(m){
var t=m.querySelector('.text'),f=m.querySelector('.file-name');
var s=((t?t.textContent:'')+' '+(f?f.textContent:'')).toLowerCase();
if(s.indexOf(q)>=0)SR.push(m.dataset.mid);});
SR.reverse();SI=SR.length?0:-1;showSR(noJump);}
function showSR(noJump){$('scount').textContent=SR.length?(SI+1)+' из '+SR.length:($('sinp').value.trim()?'нет':'');
if(SI>=0&&!noJump)jump(SR[SI]);}
function stepSearch(d){if(!SR.length)return;SI=Math.max(0,Math.min(SR.length-1,SI+d));showSR();}
/* ====== Auth: НЕ СБРАСЫВАЕМ ПОЛЯ ПРИ ПОВТОРНЫХ ВЫЗОВАХ ====== */
var _authMode = null;
function showAuthScreen(mode, nick, hint){
  var prevMode = _authMode;
  _authMode = mode;
  $('auth-screen').classList.add('show');
  $('auth-register-box').style.display = mode==='register' ? 'block' : 'none';
  $('auth-login-box').style.display = mode==='login' ? 'block' : 'none';
  if(mode==='login'){
    if(prevMode !== 'login'){
      $('login-nick').value = nick || '';
      $('login-pass').value = '';
      $('login-err').textContent = '';
    }
    if(hint)$('login-hint').textContent = hint;
  } else {
    if(prevMode !== 'register'){
      $('reg-nick').value = nick || '';
      $('reg-err').textContent = '';
    }
  }
}
function hideAuthScreen(){_authMode=null;$('auth-screen').classList.remove('show');}
function submitRegister(){
enqueue('register_account',{
nick:$('reg-nick').value,
first_name:$('reg-first').value,
last_name:$('reg-last').value,
password:$('reg-pass').value
});
}
function setRegisterError(msg){$('reg-err').textContent=msg||'';}
function submitLogin(){
enqueue('login_account',{
nick:$('login-nick').value,
password:$('login-pass').value
});
}
function setLoginError(msg){$('login-err').textContent=msg||'';}
function renderCallOverlay(c){
var ov=$('call-overlay');
if(!c || !c.active){ov.classList.remove('show','muted-state');return;}
ov.classList.add('show');
ov.classList.toggle('muted-state',!!c.muted);
$('call-avatar').innerHTML=c.avatar_html||'';
$('call-peer-name').innerHTML=esc(c.peer||'')+(c.verified?IG_BADGE:'');
$('call-sub').textContent=c.status_text||'Звонок...';
var ctrl=$('call-controls');
if(c.state==='incoming'){
ctrl.innerHTML='<button class="cbtn accept" title="Ответить" onclick="enqueue(\'accept_call\',{})">'+CALL_SVG+'</button>'+
'<button class="cbtn hangup" title="Отклонить" onclick="enqueue(\'hangup_call\',{})">'+CALL_END_SVG+'</button>';
} else {
var micIcon = c.muted ? MIC_SVG_OFF : MIC_SVG_ON;
ctrl.innerHTML='<button class="cbtn mic '+(c.muted?'muted':'')+'" title="'+(c.muted?'Включить микрофон':'Отключить микрофон')+'" onclick="enqueue(\'toggle_mic\',{})">'+micIcon+'</button>'+
'<button class="cbtn hangup" title="Завершить звонок" onclick="enqueue(\'hangup_call\',{})">'+CALL_END_SVG+'</button>';
}
}
function setLockScreen(locked){
APP_LOCKED=!!locked;
$('lock-screen').classList.toggle('show',APP_LOCKED);
if(APP_LOCKED){$('lock-inp').value='';$('lock-err').textContent='';setTimeout(function(){$('lock-inp').focus();},50);}
}
function submitUnlock(){enqueue('unlock',{code:$('lock-inp').value});}
function unlockFailed(){$('lock-err').textContent='Неверный код-пароль';$('lock-inp').select();}
$('lock-inp').addEventListener('keydown',function(e){if(e.key==='Enter')submitUnlock();});
function closeModal(){$('modal').classList.remove('show');}
function _showModal(title,body,hasInput,defaultValue,btns,cbname){
$('modal-title').textContent=title||'';
$('modal-body').textContent=body||'';
$('modal-body').style.display=body?'':'none';
var ir=$('modal-input-row');ir.style.display=hasInput?'':'none';
if(hasInput){var inp=$('modal-input');inp.value=defaultValue||'';inp.rows=1;inp.style.height='auto';}
$('modal-actions').innerHTML=btns;
$('modal').dataset.cb=cbname||'';
$('modal').classList.add('show');
if(hasInput)setTimeout(function(){var i=$('modal-input');i.focus();i.select();},40);
}
function showPrompt(title,label,def,cb){_showModal(title,label,true,def,
'<button class="btn-secondary" data-mact="cancel">Отмена</button><button class="btn-primary" data-mact="ok">OK</button>',cb);}
function showConfirm(title,text,cb,danger){_showModal(title,text,false,'',
'<button class="btn-secondary" data-mact="cancel">Отмена</button><button class="'+(danger?'btn-danger':'btn-primary')+'" data-mact="ok">OK</button>',cb);}
function showInfo(title,text,cb){_showModal(title,text,false,'',
'<button class="btn-primary" data-mact="ok">OK</button>',cb||'');}
function showProfileModal(p){
$('prof-modal-title').textContent=p.is_self?'Мой профиль':(p.is_secret?'Секретный чат':'Профиль');
var badge = p.verified ? IG_BADGE : '';
var html='<div class="profile-card"><div class="profile-hero">'+p.avatar_html+
'<div class="profile-hero-info"><div class="profile-hero-name"><span>'+esc(p.display_name)+'</span>'+badge+'</div>'+
'<div class="profile-hero-sub">'+esc(p.status||'')+'</div></div></div><div class="profile-rows">';
if(p.username){html+='<div class="prow"><div class="prow-lbl">Ник</div><div class="prow-val link">@'+esc(p.username)+'</div></div>';}
if(p.full_name){html+='<div class="prow"><div class="prow-lbl">Имя и фамилия</div><div class="prow-val">'+esc(p.full_name)+'</div></div>';}
if(p.bio){html+='<div class="prow"><div class="prow-lbl">О себе</div><div class="prow-val">'+esc(p.bio)+'</div></div>';}
if(p.is_secret){
html+='<div class="prow"><div class="prow-lbl">Отпечаток ключа E2E</div><div class="prow-val" style="font-size:18px">'+esc(p.fingerprint||'')+'</div></div>';
html+='<div class="prow"><div class="prow-lbl">Таймер самоуничтожения</div><div class="prow-val">'+esc(p.ttl_label||'Выключен')+'</div></div>';
}
if(p.stats){html+='<div class="prow"><div class="prow-lbl">Статистика</div><div class="prow-val">'+esc(p.stats)+'</div></div>';}
html+='</div><div class="modal-actions">';
if(p.is_self){html+='<button class="btn-primary" onclick="$(\'profile-modal\').classList.remove(\'show\');enqueue(\'settings\',{tab:\'profile\'})">Редактировать</button>';}
else {
if(p.cid){
html+='<button class="btn-secondary" onclick="$(\'profile-modal\').classList.remove(\'show\');enqueue(\'open\',{cid:\''+esc(p.cid)+'\'})">Открыть чат</button>';
html+='<button class="btn-primary" onclick="$(\'profile-modal\').classList.remove(\'show\');enqueue(\'start_call\',{cid:\''+esc(p.cid)+'\'})">Позвонить</button>';
}
if(p.can_block){html+='<button class="'+(p.is_blocked?'btn-secondary':'btn-danger')+'" onclick="$(\'profile-modal\').classList.remove(\'show\');enqueue(\'toggle_block\',{target:\''+esc(p.block_target)+'\'})">'+(p.is_blocked?'Разблокировать':'Заблокировать')+'</button>';}
}
html+='<button class="btn-secondary" onclick="$(\'profile-modal\').classList.remove(\'show\')">Закрыть</button></div></div>';
$('prof-modal-body').innerHTML=html;
$('profile-modal').classList.add('show');
}
function showGroupModal(g){
var canEdit = g.is_owner || g.is_admin || !g.only_admins_edit;
var html='<div class="grp-card"><div class="grp-section"><div class="grp-sec-title">Основные сведения</div>';
html+='<label>Название<input type="text" id="gm-name" value="'+esc(g.name)+'" '+(canEdit?'':'disabled')+'></label>';
html+='<label>Описание<textarea id="gm-desc" rows="2" '+(canEdit?'':'disabled')+'>'+esc(g.description||'')+'</textarea></label></div>';
if(g.kind==='group'){
html+='<div class="grp-section"><div class="grp-sec-title">Права участников</div>';
html+='<label class="chk"><input type="checkbox" id="gm-adm-edit" '+(g.only_admins_edit?'checked':'')+' '+(g.is_owner?'':'disabled')+'>Только админы меняют название и описание</label>';
html+='<label class="chk"><input type="checkbox" id="gm-adm-pin" '+(g.only_admins_pin?'checked':'')+' '+(g.is_owner?'':'disabled')+'>Только админы закрепляют сообщения</label>';
html+='<label class="chk"><input type="checkbox" id="gm-allow-media" '+(g.allow_media!==false?'checked':'')+' '+(g.is_owner?'':'disabled')+'>Разрешить отправку файлов</label></div>';
html+='<div class="grp-section"><div class="grp-sec-title">Участники ('+g.members.length+')</div>';
if(g.is_owner || g.is_admin){
html+='<div class="inline-add"><input type="text" id="gm-add-inp" placeholder="Ник участника...">'+
'<button class="btn-primary" onclick="groupAddMember(\''+esc(g.cid)+'\')">Добавить</button></div>';
}
html+='<div class="member-list">';
g.members.forEach(function(m){
var roleBadge = m.role==='owner' ? '<span class="member-role owner">Владелец</span>' :
(m.role==='admin' ? '<span class="member-role">Админ</span>' : '');
html+='<div class="member-row"><div class="member-info"><span>'+esc(m.name)+'</span>'+roleBadge+'</div><div class="member-btns">';
if(!m.is_self && g.is_owner){html+='<button class="btn-secondary" onclick="enqueue(\'group_toggle_admin\',{cid:\''+esc(g.cid)+'\',member:\''+esc(m.raw)+'\'})">'+(m.role==='admin'?'Снять админа':'Админ')+'</button>';}
if(!m.is_self && (g.is_owner || (g.is_admin && m.role==='member'))){html+='<button class="btn-danger" onclick="enqueue(\'group_kick\',{cid:\''+esc(g.cid)+'\',member:\''+esc(m.raw)+'\'})">Удалить</button>';}
html+='</div></div>';
});
html+='</div></div>';
}
html+='<div class="modal-actions">';
html+='<button class="btn-danger" style="margin-right:auto" onclick="$(\'group-modal\').classList.remove(\'show\');enqueue(\'group_leave\',{cid:\''+esc(g.cid)+'\'})">Покинуть</button>';
if(canEdit || g.is_owner){html+='<button class="btn-primary" onclick="saveGroupSettings(\''+esc(g.cid)+'\')">Сохранить</button>';}
html+='<button class="btn-secondary" onclick="$(\'group-modal\').classList.remove(\'show\')">Закрыть</button></div></div>';
$('group-modal-body').innerHTML=html;
$('group-modal').classList.add('show');
}
function groupAddMember(cid){
var v=$('gm-add-inp').value.trim();
if(!v)return;
$('gm-add-inp').value='';
enqueue('group_add_member',{cid:cid,member:v});
}
function saveGroupSettings(cid){
var admEdit=$('gm-adm-edit'), admPin=$('gm-adm-pin'), allowMedia=$('gm-allow-media');
enqueue('group_save',{
cid:cid,
name:$('gm-name').value,
description:$('gm-desc').value,
only_admins_edit: admEdit ? admEdit.checked : false,
only_admins_pin: admPin ? admPin.checked : false,
allow_media: allowMedia ? allowMedia.checked : true
});
$('group-modal').classList.remove('show');
}
var _ctxOutside=null;
function closeCtx(){$('ctx').classList.remove('show');
if(_ctxOutside){document.removeEventListener('mousedown',_ctxOutside);_ctxOutside=null;}}
function showContextMenu(items,x,y){
var M=$('ctx');M.innerHTML='';
items.forEach(function(it){
if(it.type==='sep'){var d=document.createElement('div');d.className='ctx-sep';M.appendChild(d);}
else if(it.type==='reactions'){
var row=document.createElement('div');row.className='ctx-reactions';
(it.reactions||[]).forEach(function(r){
var b=document.createElement('button');b.textContent=r;
b.addEventListener('click',function(){closeCtx();enqueue('ctx_choice',{id:'react',r:r});});
row.appendChild(b);
});
M.appendChild(row);
} else {
var d=document.createElement('div');d.className='ctx-item';
d.textContent=it.label||'';
d.addEventListener('click',function(){closeCtx();enqueue('ctx_choice',{id:it.id});});
M.appendChild(d);
}
});
M.classList.add('show');
M.style.left='0px';M.style.top='0px';
var r=M.getBoundingClientRect();
var px=Math.max(4,Math.min(x,window.innerWidth-r.width-6));
var py=Math.max(4,Math.min(y,window.innerHeight-r.height-6));
M.style.left=px+'px';M.style.top=py+'px';
if(_ctxOutside)document.removeEventListener('mousedown',_ctxOutside);
_ctxOutside=function(e){if(!e.target.closest('#ctx')){closeCtx();}};
setTimeout(function(){document.addEventListener('mousedown',_ctxOutside);},10);
}
function switchStab(name){
document.querySelectorAll('#settings-modal .stab-btn').forEach(function(b){
b.classList.toggle('active',b.dataset.stab===name);});
document.querySelectorAll('#settings-modal .stab').forEach(function(s){
s.style.display=s.dataset.stab===name?'':'none';});
}
function showSettings(data,tab){
document.querySelectorAll('#settings-modal [data-key]').forEach(function(el){
var v=data[el.dataset.key];
if(el.type==='checkbox')el.checked=!!v;
else el.value=v==null?'':v;
});
$('data-dir-path').textContent=data.data_dir||'';
var bl=data.blocked_users||[];
$('blocked-count').textContent=bl.length;
var blEl=$('blocked-list');blEl.innerHTML='';
if(!bl.length){blEl.innerHTML='<span class="hint">Список пуст</span>';}
else bl.forEach(function(u){
var b=document.createElement('button');b.className='btn-secondary';b.style.padding='4px 10px';b.style.fontSize='12px';
b.textContent='✕ '+u;
b.onclick=function(){enqueue('toggle_block',{target:u,refresh_settings:true});};
blEl.appendChild(b);
});
switchStab(tab||'profile');
$('settings-modal').classList.add('show');
}
function saveSettings(){
var d={};
document.querySelectorAll('#settings-modal [data-key]').forEach(function(el){
var k=el.dataset.key;
if(el.type==='checkbox')d[k]=el.checked;
else if(el.type==='number')d[k]=parseInt(el.value,10)||0;
else d[k]=el.value;
});
$('settings-modal').classList.remove('show');
enqueue('save_settings',d);
}
function showContacts(list){
var L=$('contacts-list');L.innerHTML='';
if(!list||!list.length){L.innerHTML='<div class="hint" style="padding:20px;text-align:center">Контактов пока нет</div>';}
else list.forEach(function(c){
var it=document.createElement('div');it.className='contact-item';
var n=document.createElement('span');n.className='contact-name';
n.innerHTML='<span>'+esc(c.name)+'</span>'+(c.verified?IG_BADGE:'');
it.appendChild(n);
var b0=document.createElement('button');b0.textContent='Профиль';
b0.onclick=function(){$('contacts-modal').classList.remove('show');enqueue('open_profile',{cid:c.cid});};
var b1=document.createElement('button');b1.textContent='Чат';
b1.onclick=function(){$('contacts-modal').classList.remove('show');enqueue('open',{cid:c.cid});};
var b2=document.createElement('button');b2.textContent='Звонок';
b2.onclick=function(){$('contacts-modal').classList.remove('show');enqueue('start_call',{cid:c.cid});};
var b3=document.createElement('button');b3.textContent='Удалить';
b3.onclick=function(){enqueue('contact_delete',{cid:c.cid});};
it.appendChild(b0);it.appendChild(b1);it.appendChild(b2);it.appendChild(b3);L.appendChild(it);
});
$('contact-add-btn').onclick=function(){$('contacts-modal').classList.remove('show');enqueue('contact_new',{});};
$('contacts-modal').classList.add('show');
}
function applyState(s){
if(s.locked!==undefined)setLockScreen(s.locked);
if(s.cur!==CUR){closeSearch();}
CUR=s.cur;
var cls=(s.cur?'chat-open':'no-chat');
if(s.theme==='light')cls+=' light';
if(s.compact)cls+=' compact';
if(s.wall&&s.wall!=='0')cls+=' wall-'+s.wall;
document.body.className=cls;
if(s.accent){
document.documentElement.style.setProperty('--accent',s.accent);
document.documentElement.style.setProperty('--link',s.accent);
}
if(s.font_size){
var fs={sm:'13px',md:'14px',lg:'16px'}[s.font_size]||'14px';
document.documentElement.style.setProperty('--msize',fs);
}
if(s.radius){
var rd={sm:'10px',md:'15px',lg:'20px'}[s.radius]||'15px';
document.documentElement.style.setProperty('--radius',rd);
}
if(s.settings)SETTINGS=s.settings;
$('menu-lock-btn').style.display=s.has_passcode?'flex':'none';
$('me').innerHTML=s.me;
if(s.bleLabel!=null)$('ble-label').textContent=s.bleLabel;
$('theme-label').textContent=s.themeLabel;
var micBtn=$('micquickbtn');
micBtn.classList.toggle('active-mic',!!s.mic_muted);
micBtn.innerHTML=s.mic_muted?MIC_SVG_OFF:MIC_SVG_ON;
micBtn.title=s.mic_muted?'Микрофон выключен':'Микрофон включён';
window._SIDEBAR_HTML=s.sidebar;
if(!$('search').value.trim()){$('chat-list').innerHTML=s.sidebar;}
if(s.call)renderCallOverlay(s.call);
if(!s.cur)return;
$('hdr').innerHTML=s.header;
$('ttlbtn').style.display=s.is_secret?'flex':'none';
if(s.is_secret){
$('ttlpill').textContent=s.ttl_short||'';
$('ttlpill').style.display=s.ttl_short?'block':'none';
}
var M=$('msgs'),was=atBottom(M),old=M.scrollTop;
M.innerHTML=s.msgs;
if(s.scroll==='bottom'||(s.scroll==='keep'&&was))toBottom();
else if(s.scroll==='unread'){var u=$('unread-sep');if(u){u.scrollIntoView({block:'start'});STICK=false;}else toBottom();}
else M.scrollTop=old;
var p=s.pinned;setBar('pbar',p);if(p){$('ptext').textContent=p.text;$('pbody').dataset.jump=p.mid;}
var b=s.bar;setBar('rbar',b);
if(b){$('rtitle').textContent=b.title;$('rtext').textContent=b.text;$('ricon').innerHTML=b.icon;$('rbody').dataset.jump=b.mid;}
if(s.input!==null&&s.input!==undefined){$('inp').value=s.input;autoGrow();}
if(s.focus)$('inp').focus();
if($('sbar').classList.contains('show')&&$('sinp').value.trim())runSearch(true);
updBtn();
}
$('inp').addEventListener('input',onInput);
$('inp').addEventListener('keydown',function(e){
if(e.key==='Enter'&&!e.isComposing){
var sendByEnter = SETTINGS.send_on_enter!==false;
if(sendByEnter&&!e.shiftKey&&!e.ctrlKey){e.preventDefault();sendMsg();return;}
if(!sendByEnter&&(e.ctrlKey||e.metaKey)){e.preventDefault();sendMsg();return;}
}
else if(e.key==='ArrowUp'&&!$('inp').value){e.preventDefault();act('edit_last');}
});
$('search').addEventListener('input',runSidebarSearch);
$('sinp').addEventListener('input',function(){runSearch();});
$('sinp').addEventListener('keydown',function(e){if(e.key==='Enter'){e.preventDefault();stepSearch(e.shiftKey?-1:1);}});
$('msgs').addEventListener('scroll',function(){STICK=atBottom($('msgs'));updBtn();});
$('modal-input').addEventListener('input',function(){this.style.height='auto';this.style.height=Math.min(this.scrollHeight,200)+'px';});
$('modal-input').addEventListener('keydown',function(e){
if(e.key==='Enter'&&!e.shiftKey&&!e.isComposing){
e.preventDefault();
var cb=$('modal').dataset.cb,v=$('modal-input').value;
closeModal();if(cb)enqueue(cb,{value:v});
}
});
['modal','settings-modal','contacts-modal','profile-modal','group-modal'].forEach(function(id){
$(id).addEventListener('click',function(e){
if(e.target===this){
if(id==='modal'){var cb=this.dataset.cb;closeModal();if(cb)enqueue(cb,{cancelled:true});}
else this.classList.remove('show');
}
});
});
document.addEventListener('keydown',function(e){
if(APP_LOCKED)return;
if(e.key==='Escape'){
if($('modal').classList.contains('show')){var cb=$('modal').dataset.cb;closeModal();if(cb)enqueue(cb,{cancelled:true});}
else if($('profile-modal').classList.contains('show'))$('profile-modal').classList.remove('show');
else if($('group-modal').classList.contains('show'))$('group-modal').classList.remove('show');
else if($('settings-modal').classList.contains('show'))$('settings-modal').classList.remove('show');
else if($('contacts-modal').classList.contains('show'))$('contacts-modal').classList.remove('show');
else if($('ctx').classList.contains('show'))closeCtx();
else if($('emoji').classList.contains('open'))$('emoji').classList.remove('open');
else if($('menu').classList.contains('open'))$('menu').classList.remove('open');
else if($('sbar').classList.contains('show')){closeSearch();$('inp').focus();}
else if($('rbar').classList.contains('show'))act('cancel');
else if(document.activeElement===$('search')&&$('search').value){$('search').value='';runSidebarSearch();}
else if(CUR)act('back');
e.preventDefault();return;
}
if((e.ctrlKey||e.metaKey)&&e.code==='KeyF'){e.preventDefault();openSearch();}
});
document.addEventListener('click',function(e){
var t=e.target,x;
if(x=t.closest('.stab-btn')){switchStab(x.dataset.stab);return;}
if(x=t.closest('[data-mact]')){
var cb=$('modal').dataset.cb;
if(x.dataset.mact==='cancel'){closeModal();if(cb)enqueue(cb,{cancelled:true});}
else if(x.dataset.mact==='ok'){
var hasInput=$('modal-input-row').style.display!=='none';
var v=hasInput?$('modal-input').value:true;
closeModal();if(cb)enqueue(cb,{value:v});
}
return;
}
if(!t.closest('#emoji')&&!t.closest('#ebtn'))$('emoji').classList.remove('open');
if(!t.closest('#menu')&&!t.closest('#burger'))$('menu').classList.remove('open');
if(x=t.closest('.spoiler')){if(!x.classList.contains('shown')){x.classList.add('shown');e.preventDefault();}return;}
if(t.closest('a[href]'))return;
if(x=t.closest('#emoji button')){insertEmoji(x.dataset.e);return;}
if(t.closest('#burger')){$('menu').classList.toggle('open');return;}
if(t.closest('#ebtn')){$('emoji').classList.toggle('open');return;}
if(t.closest('#send')){sendMsg();$('inp').focus();return;}
if(t.closest('#sclear')){$('search').value='';runSidebarSearch();$('search').focus();return;}
if(t.closest('#sbtn')){openSearch();return;}
if(t.closest('#sclose')){closeSearch();return;}
if(t.closest('#sup')){stepSearch(1);return;}
if(t.closest('#sdown')){stepSearch(-1);return;}
if(t.closest('#sdbtn')){toBottom();return;}
if(x=t.closest('[data-jump]')){jump(x.dataset.jump);return;}
if(x=t.closest('[data-open]')){act('open_file',{mid:+x.dataset.open});return;}
if(x=t.closest('.react')){act('react',{mid:+x.dataset.mid,r:x.dataset.r});return;}
if(x=t.closest('.chat-item')){if(x.dataset.cid)act('open',{cid:x.dataset.cid});return;}
if(x=t.closest('[data-act]')){$('menu').classList.remove('open');act(x.dataset.act,{x:e.clientX,y:e.clientY});return;}
});
document.addEventListener('dblclick',function(e){
var m=e.target.closest('.message');
if(m&&!e.target.closest('a,.spoiler,[data-open]')){window.getSelection().removeAllRanges();act('reply',{mid:+m.dataset.mid});}
});
document.addEventListener('contextmenu',function(e){
var t=e.target,x;
if(t.closest('textarea,input'))return;
e.preventDefault();
if(x=t.closest('.chat-item')){if(x.dataset.cid)act('ctx_chat',{cid:x.dataset.cid,x:e.clientX,y:e.clientY});return;}
if(x=t.closest('.message'))act('ctx_msg',{mid:+x.dataset.mid,sel:String(window.getSelection()||''),x:e.clientX,y:e.clientY});
});
</script>
</body></html>
"""


def esc(s):
    return html.escape(str(s or ""), quote=True)


def oneline(s, n=120):
    s = re.sub(r"\s+", " ", str(s or "")).strip()
    return s[:n]


def plural(n, one, few, many):
    n = abs(n) % 100
    if 10 < n < 20:
        return many
    n %= 10
    if n == 1:
        return one
    if 2 <= n <= 4:
        return few
    return many


def fmt_size(n):
    for unit in ("Б", "КБ", "МБ", "ГБ"):
        if n < 1024 or unit == "ГБ":
            return f"{n:.0f} {unit}" if unit == "Б" else f"{n:.1f} {unit}"
        n /= 1024


def fmt_ttl(sec):
    sec = int(sec or 0)
    if sec <= 0:
        return "Выкл."
    if sec < 60:
        return f"{sec} сек"
    if sec < 3600:
        return f"{sec // 60} мин"
    return f"{sec // 3600} ч"


def is_emoji_only(t):
    t = (t or "").strip()
    if not t or len(t) > 12:
        return False
    for ch in t:
        o = ord(ch)
        if ch in "\u200d\ufe0f\u20e3 ":
            continue
        if (0x1F000 <= o <= 0x1FAFF or 0x2600 <= o <= 0x27BF or 0x2B00 <= o <= 0x2BFF
                or 0x2190 <= o <= 0x21FF or o in (0x2764, 0x203C, 0x2049)):
            continue
        return False
    return True


def render_markdown(text):
    s = html.escape((text or "").replace("\x00", ""), quote=True)
    ph = []

    def stash(h):
        ph.append(h)
        return f"\x00{len(ph) - 1}\x00"

    s = re.sub(r"```(?:[\w+-]*\n)?(.+?)```",
               lambda m: stash(f"<pre>{m.group(1).strip(chr(10))}</pre>"), s, flags=re.S)
    s = re.sub(r"`([^`\n]+)`", lambda m: stash(f"<code>{m.group(1)}</code>"), s)

    def link(m):
        url, tail = m.group(0), ""
        changed = True
        while changed:
            changed = False
            for t in ("&quot;", "&#x27;", "&gt;", ".", ",", "!", "?", ")", ";", ":"):
                if url.endswith(t) and len(url) > len(t) + 10:
                    url, tail, changed = url[:-len(t)], t + tail, True
                    break
        return stash(f'<a href="{url}">{url}</a>') + tail

    s = re.sub(r"https?://[^\s<>]+", link, s)
    s = re.sub(r"\|\|(.+?)\|\|", r'<span class="spoiler">\1</span>', s, flags=re.S)
    s = re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", s, flags=re.S)
    s = re.sub(r"__(.+?)__", r"<i>\1</i>", s, flags=re.S)
    s = re.sub(r"(?<![\w_])_(?!_)([^_\n]+?)_(?![\w_])", r"<i>\1</i>", s)
    s = re.sub(r"~~(.+?)~~", r"<s>\1</s>", s, flags=re.S)
    return re.sub(r"\x00(\d+)\x00", lambda m: ph[int(m.group(1))], s)


def make_app_icon():
    pm = QPixmap(64, 64)
    pm.fill(Qt.transparent)
    p = QPainter(pm)
    p.setRenderHint(QPainter.Antialiasing)
    p.setBrush(QColor("#2a9ef1"))
    p.setPen(Qt.NoPen)
    p.drawEllipse(2, 2, 60, 60)
    p.setPen(QColor("#ffffff"))
    f = QFont()
    f.setPixelSize(26)
    f.setBold(True)
    p.setFont(f)
    p.drawText(pm.rect(), Qt.AlignCenter, "M")
    p.end()
    return QIcon(pm)


def load_qwebchannel_js():
    f = QFile(":/qtwebchannel/qwebchannel.js")
    if f.open(QIODevice.ReadOnly):
        js = bytes(f.readAll()).decode("utf-8")
        f.close()
        return js.replace("</script", "<\\/script")
    return 'document.write(\'<script src="qrc:///qtwebchannel/qwebchannel.js"><\\/script>\')'


try:
    from bleak import BleakClient, BleakScanner
    from bless import BlessServer, GATTAttributePermissions, GATTCharacteristicProperties
    BLE_AVAILABLE = True
    BLE_IMPORT_ERROR = ""
except Exception as _e:  # noqa: BLE001
    BLE_AVAILABLE = False
    BLE_IMPORT_ERROR = str(_e)

BLE_SERVICE_UUID = "6b1f0001-5d3c-4c8e-9a51-7a2f6c1d9e01"
BLE_INFO_UUID = "6b1f0002-5d3c-4c8e-9a51-7a2f6c1d9e01"
BLE_RX_UUID = "6b1f0003-5d3c-4c8e-9a51-7a2f6c1d9e01"
BLE_ADV_NAME = "PGram"
BLE_HDR = struct.Struct(">IHH")
BLE_PEER_TTL = 45
BLE_INFO_TTL = 120
BLE_SCAN_TIME = 4.0
BLE_SCAN_PAUSE = 2.0
BLE_MAX_MSG = 2 * 1024 * 1024
MAX_BLE_FILE = 256 * 1024


def name_hash(name):
    return hashlib.sha256(str(name).strip().lstrip("@").encode("utf-8")).digest()[:8]


def ble_info_bytes(name):
    short = str(name).strip().lstrip("@").encode("utf-8")[:12].decode("utf-8", "ignore").encode("utf-8")
    return name_hash(name) + short


class BleTransport(QObject):
    received = pyqtSignal(str)
    peers_changed = pyqtSignal(str)
    send_done = pyqtSignal(str, bool)
    state_changed = pyqtSignal(str, str)

    def __init__(self, user_name, parent=None):
        super().__init__(parent)
        self._info = ble_info_bytes(user_name)
        self._my_hash = name_hash(user_name)
        self._loop = None
        self._thread = None
        self._stop = None
        self._lock = None
        self._server = None
        self._peers = {}
        self._devs = {}
        self._asm = {}
        self._asm_lock = threading.Lock()

    def start(self):
        if self._thread and self._thread.is_alive():
            return
        self._thread = threading.Thread(target=self._run, name="ble", daemon=True)
        self._thread.start()

    def stop(self, wait=2.0):
        loop, ev = self._loop, self._stop
        if loop and ev and loop.is_running():
            loop.call_soon_threadsafe(ev.set)
        if self._thread:
            self._thread.join(wait)
        self._thread = None

    def set_name(self, name):
        self._info = ble_info_bytes(name)
        self._my_hash = name_hash(name)

    def send(self, addr, data, token):
        loop = self._loop
        if not loop or not loop.is_running():
            self.send_done.emit(token, False)
            return
        fut = asyncio.run_coroutine_threadsafe(self._send(addr, data), loop)

        def fin(f):
            ok = not f.cancelled() and f.exception() is None and bool(f.result())
            self.send_done.emit(token, ok)

        fut.add_done_callback(fin)

    def _run(self):
        loop = asyncio.new_event_loop()
        asyncio.set_event_loop(loop)
        self._loop = loop
        try:
            loop.run_until_complete(self._main())
        except Exception as e:  # noqa: BLE001
            self.state_changed.emit("error", f"{type(e).__name__}: {e}")
        finally:
            try:
                loop.run_until_complete(loop.shutdown_asyncgens())
            except Exception:  # noqa: BLE001
                pass
            loop.close()
            self._loop = None

    async def _main(self):
        self._stop = asyncio.Event()
        self._lock = asyncio.Lock()
        try:
            await self._start_server()
            self.state_changed.emit("ok", "")
        except Exception as e:  # noqa: BLE001
            self.state_changed.emit("error", f"GATT-сервер: {type(e).__name__}: {e}")
        fails = 0
        while not self._stop.is_set():
            try:
                await self._scan_cycle()
                fails = 0
            except Exception:  # noqa: BLE001
                fails += 1
            try:
                await asyncio.wait_for(self._stop.wait(), BLE_SCAN_PAUSE + min(fails, 5) * 2)
            except asyncio.TimeoutError:
                pass
        if self._server:
            try:
                await self._server.stop()
            except Exception:  # noqa: BLE001
                pass

    async def _start_server(self):
        srv = BlessServer(name=BLE_ADV_NAME, loop=asyncio.get_running_loop())
        srv.read_request_func = self._on_read
        srv.write_request_func = self._on_write
        await srv.add_new_service(BLE_SERVICE_UUID)
        await srv.add_new_characteristic(
            BLE_SERVICE_UUID, BLE_INFO_UUID, GATTCharacteristicProperties.read,
            bytearray(self._info), GATTAttributePermissions.readable)
        await srv.add_new_characteristic(
            BLE_SERVICE_UUID, BLE_RX_UUID,
            GATTCharacteristicProperties.write | GATTCharacteristicProperties.write_without_response,
            bytearray(b""), GATTAttributePermissions.writeable)
        await srv.start()
        self._server = srv

    def _on_read(self, characteristic, **kwargs):
        if str(characteristic.uuid).lower() == BLE_INFO_UUID:
            return bytearray(self._info)
        return bytearray(characteristic.value or b"")

    def _on_write(self, characteristic, value, **kwargs):
        if str(characteristic.uuid).lower() != BLE_RX_UUID:
            return
        b = bytes(value or b"")
        if len(b) <= BLE_HDR.size:
            return
        msg_id, seq, total = BLE_HDR.unpack_from(b)
        if total == 0 or seq >= total:
            return
        now = time.time()
        done = None
        with self._asm_lock:
            for k in [k for k, v in self._asm.items() if now - v["ts"] > 90]:
                del self._asm[k]
            a = self._asm.get(msg_id)
            if a is None or a["total"] != total:
                if len(self._asm) > 32:
                    return
                a = self._asm[msg_id] = {"total": total, "parts": {}, "size": 0, "ts": now}
            if seq not in a["parts"]:
                a["parts"][seq] = b[BLE_HDR.size:]
                a["size"] += len(b) - BLE_HDR.size
                a["ts"] = now
            if a["size"] > BLE_MAX_MSG:
                del self._asm[msg_id]
                return
            if len(a["parts"]) == total:
                done = b"".join(a["parts"][i] for i in range(total))
                del self._asm[msg_id]
        if done is not None:
            try:
                text = zlib.decompress(done).decode("utf-8")
                json.loads(text)
            except (zlib.error, UnicodeDecodeError, ValueError):
                return
            self.received.emit(text)

    async def _scan_cycle(self):
        async with self._lock:
            found = await BleakScanner.discover(timeout=BLE_SCAN_TIME, return_adv=True,
                                                service_uuids=[BLE_SERVICE_UUID])
            now = time.time()
            for addr, (dev, adv) in found.items():
                if self._stop.is_set():
                    break
                uuids = [str(u).lower() for u in (adv.service_uuids or [])]
                if BLE_SERVICE_UUID not in uuids:
                    continue
                self._devs[addr] = dev
                p = self._peers.get(addr)
                if p and now - p["info_ts"] < BLE_INFO_TTL:
                    p["seen"], p["rssi"] = now, adv.rssi
                    continue
                info = await self._read_info(dev)
                if not info or len(info) < 8:
                    if p:
                        p["seen"], p["rssi"] = now, adv.rssi
                    continue
                h = bytes(info[:8])
                if h == self._my_hash:
                    continue
                self._peers[addr] = {"addr": addr, "hash": h.hex(),
                                     "short": bytes(info[8:]).decode("utf-8", "ignore"),
                                     "rssi": adv.rssi, "seen": now, "info_ts": now}
            for addr in [a for a, p in self._peers.items() if now - p["seen"] > BLE_PEER_TTL * 4]:
                self._peers.pop(addr, None)
                self._devs.pop(addr, None)
            snap = [{k: p[k] for k in ("addr", "hash", "short", "rssi", "seen")} for p in self._peers.values()]
            self.peers_changed.emit(json.dumps(snap, ensure_ascii=False))

    async def _read_info(self, dev):
        try:
            async with self._lock:
                async with BleakClient(dev, timeout=10.0) as cl:
                    return await cl.read_gatt_char(BLE_INFO_UUID)
        except Exception:  # noqa: BLE001
            return None

    async def _send(self, addr, data):
        if len(data) > BLE_MAX_MSG:
            return False
        dev = self._devs.get(addr) or addr
        last = None
        for attempt in range(2):
            try:
                async with self._lock:
                    async with BleakClient(dev, timeout=12.0) as cl:
                        try:
                            mtu = int(cl.mtu_size or 23)
                        except Exception:  # noqa: BLE001
                            mtu = 23
                        size = max(12, min(240, mtu - 3) - BLE_HDR.size)
                        chunks = [data[i:i + size] for i in range(0, len(data), size)] or [b""]
                        if len(chunks) > 0xFFFF:
                            return False
                        msg_id = int.from_bytes(os.urandom(4), "big")
                        for i, ch in enumerate(chunks):
                            await cl.write_gatt_char(BLE_RX_UUID, BLE_HDR.pack(msg_id, i, len(chunks)) + ch,
                                                     response=True)
                        return True
            except Exception as e:  # noqa: BLE001
                last = e
                await asyncio.sleep(1.0 + attempt)
        raise last


class Bridge(QObject):
    def __init__(self, view):
        super().__init__(view)
        self.view = view

    @pyqtSlot(str, str)
    def act(self, cmd, payload):
        self.view.dispatch(cmd, payload)


class Page(QWebEnginePage):
    def __init__(self, view):
        super().__init__(view)
        self.view = view

    def acceptNavigationRequest(self, url, nav_type, is_main):
        scheme = url.scheme()
        if not self.view.loaded:
            return True
        if scheme == "file" and is_main:
            path = url.toLocalFile()
            QTimer.singleShot(0, lambda: self.view.attach_paths([path]))
            return False
        if scheme in ("http", "https", "mailto", "ftp", "tg"):
            QDesktopServices.openUrl(url)
            return False


class Messenger(QWebEngineView):
    verified_checked = pyqtSignal(str, bool)
    api_done = pyqtSignal(object, int, object)

    def __init__(self, win):
        super().__init__(win)
        self.win = win
        self.ready = False
        self.loaded = False
        self.setPage(Page(self))
        self.channel = QWebChannel(self.page())
        self.bridge = Bridge(self)
        self.channel.registerObject("bridge", self.bridge)
        self.page().setWebChannel(self.channel)
        self.settings().setAttribute(QWebEngineSettings.LocalContentCanAccessFileUrls, True)
        self.chats = {}
        self.current = None

        self.account_registered = False
        self.account_authenticated = False
        self.password_hash = ""
        self.token = ""
        self._session_pwd = ""
        self._auth_busy = False
        self._auth_retry_at = 0.0
        self.first_name = ""
        self.last_name = ""
        self.username = ""
        self.user_bio = ""

        self.verified_nicks = set()
        self._verf_inflight = set()

        self.priv_last_seen = "all"
        self.priv_profile = "all"
        self.priv_groups = "all"
        self.passcode = ""
        self.blocked_users = []
        self.secret_default_self_destruct = False
        self.app_locked = False

        self.user_theme = "dark"
        self.server_addr = DEFAULT_SERVER
        self.ble_mode = False
        self.poll_interval = 2000
        self.accent_color = "#5288c1"
        self.font_size = "md"
        self.wallpaper = "0"
        self.compact_mode = False
        self.bubble_radius = "md"
        self.notify_on = True
        self.tray_notify = True
        self.notify_preview = True
        self.notify_sound = False
        self.send_on_enter = True
        self.save_drafts = True

        self.seen = []
        self._seen_set = set()
        self.reply_to_id = None
        self.editing_id = None
        self._unread_sep_id = None
        self._poll_reply = None
        self._dirty = False
        self._notified_cid = None
        self._pending_modal = None
        self._pending_ctx = None

        self.call_state = {
            "active": False,
            "state": "idle",
            "peer": "",
            "cid": "",
            "call_id": "",
            "started_at": 0.0,
            "muted": False,
        }

        self.lan = LanPeerTransport(lambda: self.username, parent=self)
        self.lan.packet_received.connect(self._on_lan_packet)
        self.lan.peers_updated.connect(lambda _: self.refresh())
        self.call_mgr = HttpCallManager(self._server_url, lambda: self.username, self.lan, self)
        self.call_mgr.audio_chunk_received.connect(self._on_call_audio_chunk)

        self.ble = None
        self.ble_peers = {}
        self._ble_cbs = {}
        self._ble_names = {}
        self._ble_present = frozenset()

        os.makedirs(MEDIA_DIR, exist_ok=True)
        self.load_data()
        self._ensure_saved_chat()
        if self.passcode and self.account_authenticated:
            self.app_locked = True

        self.app_icon = make_app_icon()
        self.nam = QNetworkAccessManager(self)
        self.verified_checked.connect(self._on_verified_result)
        self.api_done.connect(lambda cb, code, data: cb(code, data))

        self.tray = None
        if QSystemTrayIcon.isSystemTrayAvailable():
            self.tray = QSystemTrayIcon(self.app_icon, self)
            self.tray.setToolTip("Мессенджер")
            self.tray.activated.connect(lambda *_: self._show_window())
            self.tray.messageClicked.connect(self._open_notified)
            self.tray.show()

        self.poll_timer = QTimer(self)
        self.poll_timer.timeout.connect(self.poll_network)
        self.poll_timer.start(self.poll_interval)

        self.save_timer = QTimer(self)
        self.save_timer.timeout.connect(lambda: self._dirty and self.save_data())
        self.save_timer.start(3000)

        self.ttl_timer = QTimer(self)
        self.ttl_timer.timeout.connect(self._tick_secret_ttl)
        self.ttl_timer.start(1000)

        self.call_tick_timer = QTimer(self)
        self.call_tick_timer.timeout.connect(self._tick_call_timer)
        self.call_tick_timer.start(1000)

        self.lan.start()
        if self.ble_mode and BLE_AVAILABLE:
            QTimer.singleShot(800, self._ble_start)

        self.loadFinished.connect(self._on_loaded)
        self.setHtml(self.page_html(), QUrl.fromLocalFile(BASE_DIR + os.sep))

    @property
    def display_name(self):
        full = f"{self.first_name} {self.last_name}".strip()
        return full or self.username or "Пользователь"

    @property
    def network_id(self):
        return (self.username or "").strip().lstrip("@")

    def is_verified(self, nick):
        clean = (nick or "").strip().lstrip("@").lower()
        if not clean:
            return False
        if clean in self.verified_nicks:
            return True
        if clean not in self._verf_inflight:
            self.check_verification_async(clean)
        return False

    def check_verification_async(self, nick):
        clean = (nick or "").strip().lstrip("@").lower()
        if not clean or clean in self._verf_inflight:
            return
        self._verf_inflight.add(clean)

        def _worker():
            ok = False
            try:
                url = VERIFY_URL_TEMPLATE.format(nick=urllib.parse.quote(clean))
                req = urllib.request.Request(url, headers={"User-Agent": "MesaClient/1.0"})
                with urllib.request.urlopen(req, timeout=5.0) as resp:
                    body = resp.read().decode("utf-8", errors="ignore").strip()
                    data = json.loads(body)
                    if isinstance(data, dict):
                        val = str(data.get("verification", "")).strip().lower()
                        ok = val == "true" or data.get("verification") is True
            except Exception as e:  # noqa: BLE001
                print("[verf] check error for", clean, ":", e)
            self.verified_checked.emit(clean, ok)

        threading.Thread(target=_worker, daemon=True).start()

    def _on_verified_result(self, nick, ok):
        self._verf_inflight.discard(nick)
        changed = False
        if ok and nick not in self.verified_nicks:
            self.verified_nicks.add(nick)
            changed = True
        elif not ok and nick in self.verified_nicks:
            self.verified_nicks.remove(nick)
            changed = True
        if changed and self.ready:
            self.refresh()

    def load_data(self):
        try:
            with open(DATA_FILE, "r", encoding="utf-8") as f:
                data = json.load(f)
        except (FileNotFoundError, json.JSONDecodeError, OSError):
            return
        if not isinstance(data, dict):
            return
        self.chats = data.get("chats", {}) if isinstance(data.get("chats"), dict) else {}
        self.account_registered = bool(data.get("account_registered", False))
        self.password_hash = str(data.get("password_hash") or "")
        self.token = str(data.get("token") or "")
        self.first_name = str(data.get("first_name") or "").strip()
        self.last_name = str(data.get("last_name") or "").strip()
        self.username = str(data.get("username") or "").strip().lstrip("@")
        if self.username and NICK_RE.match(self.username) and not self.account_registered:
            self.account_registered = True
        self.account_authenticated = bool(self.account_registered and self.token)
        self.user_bio = str(data.get("user_bio") or "")
        self.verified_nicks = set(str(x).lower() for x in data.get("verified_nicks", []) if isinstance(x, str))
        self.priv_last_seen = str(data.get("priv_last_seen") or "all")
        self.priv_profile = str(data.get("priv_profile") or "all")
        self.priv_groups = str(data.get("priv_groups") or "all")
        self.passcode = str(data.get("passcode") or "")
        self.blocked_users = [str(x) for x in data.get("blocked_users", []) if isinstance(x, str)]
        self.secret_default_self_destruct = bool(data.get("secret_default_self_destruct", False))
        self.user_theme = "light" if data.get("user_theme") == "light" else "dark"
        self.server_addr = str(data.get("server_addr") or DEFAULT_SERVER)
        self.ble_mode = bool(data.get("ble_mode", False))
        self.poll_interval = int(data.get("poll_interval") or 2000)
        self.accent_color = str(data.get("accent_color") or "#5288c1")
        self.font_size = str(data.get("font_size") or "md")
        wp = str(data.get("wallpaper") or "0")
        self.wallpaper = wp if wp in ("0", "1") else "0"
        self.compact_mode = bool(data.get("compact_mode"))
        self.bubble_radius = str(data.get("bubble_radius") or "md")
        self.notify_on = bool(data.get("notify_on", True))
        self.tray_notify = bool(data.get("tray_notify", True))
        self.notify_preview = bool(data.get("notify_preview", True))
        self.notify_sound = bool(data.get("notify_sound", False))
        self.send_on_enter = bool(data.get("send_on_enter", True))
        self.save_drafts = bool(data.get("save_drafts", True))
        self.seen = [s for s in data.get("seen", []) if isinstance(s, str)][-3000:]
        self._seen_set = set(self.seen)
        for cid in list(self.chats):
            if not isinstance(self.chats[cid], dict):
                del self.chats[cid]
                continue
            self._migrate_chat(cid, self.chats[cid])

    def _migrate_chat(self, cid, c):
        c["name"] = str(c.get("name") or "Без имени")
        c.setdefault("kind", "saved" if cid == SAVED_ID else "chat")
        c.setdefault("av", AV_COLORS[sum(map(ord, cid)) % len(AV_COLORS)])
        for k, v in (
            ("unread", 0), ("members", []), ("admins", []), ("owner", ""),
            ("description", ""), ("public", False), ("only_admins_edit", False),
            ("only_admins_pin", False), ("allow_media", True), ("pinned", False),
            ("muted", False), ("draft", ""), ("last_read_id", 0), ("last_ts", 0),
            ("last_seen", 0), ("pinned_msg", None), ("peer_username", ""),
            ("peer_bio", ""), ("ttl", 0), ("dh_priv", ""), ("dh_pub", ""),
            ("peer_dh_pub", ""), ("shared_key", "")
        ):
            c.setdefault(k, v)
        if c["kind"] in ("group", "channel") and not c.get("owner"):
            c["owner"] = self.network_id
        c.pop("typing", None)
        out, max_id, used = [], 0, set()
        for m in c.get("messages", []):
            if not isinstance(m, dict) or m.get("deleted"):
                continue
            mid = m.get("id")
            if not isinstance(mid, int) or mid in used:
                mid = max_id + 1
                m["id"] = mid
            used.add(mid)
            max_id = max(max_id, mid)
            if m.get("kind") not in ("in", "out", "sys"):
                m["kind"] = "in"
            m["text"] = str(m.get("text") or "")
            m.setdefault("time", "")
            m.setdefault("date", datetime.date.today().isoformat())
            for k, v in (
                ("quote", ""), ("quote_author", ""), ("reply_id", None), ("edited", False),
                ("forwarded", False), ("forwarded_from", ""), ("sender", ""),
                ("reaction", ""), ("file", None), ("expires_at", 0)
            ):
                m.setdefault(k, v)
            m.setdefault("gid", uuid.uuid4().hex)
            if m.get("status") not in ("sending", "sent", "read", "error"):
                m["status"] = "read"
            elif m["status"] == "sending":
                m["status"] = "error"
            out.append(m)
        c["messages"] = out
        c["next_id"] = max(int(c.get("next_id") or 1), max_id + 1)

    def _ensure_saved_chat(self):
        if SAVED_ID not in self.chats:
            self.chats[SAVED_ID] = {"name": "Избранное", "kind": "saved", "av": "avs", "messages": []}
            self._migrate_chat(SAVED_ID, self.chats[SAVED_ID])

    def save_data(self):
        self._dirty = False
        tmp = DATA_FILE + ".tmp"
        try:
            with open(tmp, "w", encoding="utf-8") as f:
                json.dump({
                    "chats": self.chats,
                    "account_registered": self.account_registered,
                    "password_hash": self.password_hash,
                    "token": self.token,
                    "first_name": self.first_name,
                    "last_name": self.last_name,
                    "username": self.username,
                    "user_bio": self.user_bio,
                    "verified_nicks": sorted(self.verified_nicks),
                    "priv_last_seen": self.priv_last_seen,
                    "priv_profile": self.priv_profile,
                    "priv_groups": self.priv_groups,
                    "passcode": self.passcode,
                    "blocked_users": self.blocked_users,
                    "secret_default_self_destruct": self.secret_default_self_destruct,
                    "user_theme": self.user_theme,
                    "server_addr": self.server_addr,
                    "ble_mode": self.ble_mode,
                    "poll_interval": self.poll_interval,
                    "accent_color": self.accent_color,
                    "font_size": self.font_size,
                    "wallpaper": self.wallpaper,
                    "compact_mode": self.compact_mode,
                    "bubble_radius": self.bubble_radius,
                    "notify_on": self.notify_on,
                    "tray_notify": self.tray_notify,
                    "notify_preview": self.notify_preview,
                    "notify_sound": self.notify_sound,
                    "send_on_enter": self.send_on_enter,
                    "save_drafts": self.save_drafts,
                    "seen": self.seen[-3000:],
                }, f, ensure_ascii=False, indent=1)
            os.replace(tmp, DATA_FILE)
        except OSError as e:
            print("[save] failed:", e)

    def _sync_auth_screen(self):
        if not self.ready:
            return
        if not self.account_registered:
            self.page().runJavaScript("showAuthScreen('register','','');")
        elif not self.account_authenticated:
            self.page().runJavaScript(
                f"showAuthScreen('login',{json.dumps(self.username)},'Введите пароль для @{esc(self.username)}');"
            )
        else:
            self.page().runJavaScript("hideAuthScreen();")
        self.check_verification_async("admin")
        if self.username:
            self.check_verification_async(self.username)

    def _api_async(self, path, payload, callback):
        url = self._server_url(path)
        body = json.dumps(payload).encode("utf-8")

        def _worker():
            code, data = 0, {}
            try:
                req = urllib.request.Request(url, data=body, headers={"Content-Type": "application/json"})
                try:
                    with urllib.request.urlopen(req, timeout=6.0) as resp:
                        code, raw = resp.status, resp.read()
                except urllib.error.HTTPError as e:
                    code, raw = e.code, e.read()
                data = json.loads(raw.decode("utf-8"))
            except Exception as e:  # noqa: BLE001
                print("[auth]", path, e)
            self.api_done.emit(callback, code, data if isinstance(data, dict) else {})

        threading.Thread(target=_worker, daemon=True).start()

    def _auth_error(self, fn, text):
        self.page().runJavaScript(f"{fn}({json.dumps(text, ensure_ascii=False)});")

    def act_register_account(self, d):
        ok, clean_nick = validate_nick(d.get("nick"))
        if not ok:
            self._auth_error("setRegisterError", clean_nick)
            return
        first = str(d.get("first_name") or "").strip()
        last = str(d.get("last_name") or "").strip()
        pwd = str(d.get("password") or "")
        if not first:
            self._auth_error("setRegisterError", "Укажите имя.")
            return
        if len(pwd) < 4:
            self._auth_error("setRegisterError", "Пароль должен быть не короче 4 символов.")
            return
        if self._auth_busy:
            return
        self._auth_busy = True
        creds = {"nick": clean_nick, "password": pwd}

        def finish(code, data):
            self._auth_busy = False
            if code != 200 or not data.get("token"):
                if code == 0:
                    text = "Нет связи с сервером."
                elif code == 401:
                    text = "Этот ник уже занят."
                else:
                    text = str(data.get("error") or "Ошибка регистрации.")
                self._auth_error("setRegisterError", text)
                return
            self.username = str(data.get("nick") or clean_nick)
            self.first_name, self.last_name = first, last
            self.password_hash = hash_password(pwd)
            self.account_registered = True
            self._finish_auth(data["token"], pwd)

        def registered(code, data):
            if code == 409:
                self._api_async("/login", creds, finish)
            else:
                finish(code, data)

        self._api_async("/register", creds, registered)

    def act_login_account(self, d):
        pwd = str(d.get("password") or "")
        if not verify_password(pwd, self.password_hash):
            self._auth_error("setLoginError", "Неверный пароль.")
            return
        if not self.password_hash:
            self.password_hash = hash_password(pwd)
        self.account_authenticated = True
        self._session_pwd = pwd
        if self.passcode:
            self.app_locked = True
        self._sync_auth_screen()
        self.refresh(set_input=True, scroll="bottom", focus=True)
        self._server_login()

    def _server_login(self):
        if self._auth_busy or not self._session_pwd:
            return
        self._auth_busy = True
        self._auth_retry_at = time.time() + 15
        creds = {"nick": self.username, "password": self._session_pwd}

        def finish(code, data):
            self._auth_busy = False
            if not self._session_pwd:
                return
            if code == 200 and data.get("token"):
                self._finish_auth(data["token"], self._session_pwd)
            elif code in (400, 401, 409):
                text = "Сервер отклонил вход: пароль не совпадает или ник занят."
                if code == 400:
                    text = str(data.get("error") or text)
                self._session_pwd = ""
                self.account_authenticated = False
                self._sync_auth_screen()
                self._auth_error("setLoginError", text)

        def logged(code, data):
            if code == 404 and data.get("error") == "unknown user":
                self._api_async("/register", creds, finish)
            else:
                finish(code, data)

        self._api_async("/login", creds, logged)

    def _finish_auth(self, token, pwd):
        self.token = str(token)
        self._session_pwd = pwd
        self.account_authenticated = True
        if self.ble:
            self.ble.set_name(self.username)
        self.save_data()
        self._sync_auth_screen()
        self.check_verification_async("admin")
        self.check_verification_async(self.username)
        self.refresh(set_input=True, scroll="bottom", focus=True)

    def act_logout(self, d):
        self.account_authenticated = False
        self.token = self._session_pwd = ""
        self.save_data()
        self._sync_auth_screen()

    def _init_secret_keys(self, c):
        if not c.get("dh_priv") or not c.get("dh_pub"):
            priv, pub = dh_generate_keypair()
            c["dh_priv"] = priv
            c["dh_pub"] = pub

    def _complete_secret_dh(self, c, peer_pub):
        if not peer_pub:
            return
        self._init_secret_keys(c)
        if c.get("peer_dh_pub") == peer_pub and c.get("shared_key"):
            return
        try:
            sk = dh_shared_secret(c["dh_priv"], peer_pub)
            c["peer_dh_pub"] = peer_pub
            c["shared_key"] = sk.hex()
        except ValueError:
            pass

    def _secret_key_bytes(self, c):
        sk_hex = c.get("shared_key")
        if sk_hex:
            try:
                return bytes.fromhex(sk_hex)
            except ValueError:
                pass
        pair = ":".join(sorted([self.network_id or "me", c["name"]]))
        return hashlib.sha256(("pgram-secret-fallback:" + pair).encode("utf-8")).digest()

    def _add_sys_msg(self, cid, text):
        c = self.chats.get(cid)
        if not c:
            return
        m = self._make_msg(cid, "sys", text)
        c["messages"].append(m)
        c["last_ts"] = datetime.datetime.now().timestamp()

    def _tick_secret_ttl(self):
        now = time.time()
        changed_cur = False
        changed_any = False
        for cid, c in self.chats.items():
            if c.get("kind") != "secret":
                continue
            kept = []
            removed = False
            for m in c["messages"]:
                exp = float(m.get("expires_at") or 0)
                if exp > 0 and now >= exp:
                    removed = True
                    f = m.get("file")
                    if f and f.get("path") and os.path.isfile(f["path"]):
                        try:
                            os.remove(f["path"])
                        except OSError:
                            pass
                else:
                    kept.append(m)
            if removed:
                c["messages"] = kept
                if c.get("pinned_msg") and not self._find_msg(cid, c["pinned_msg"]):
                    c["pinned_msg"] = None
                changed_any = True
                if cid == self.current:
                    changed_cur = True
        if changed_any:
            self._dirty = True
        if changed_cur or any(c.get("kind") == "secret" for c in self.chats.values()):
            self.refresh()

    def _find_msg(self, cid, mid):
        c = self.chats.get(cid)
        if not c or mid is None:
            return None
        for m in c["messages"]:
            if m["id"] == mid:
                return m
        return None

    def _make_msg(self, cid, kind, text, reply=None, forwarded_from="", sender="", file=None):
        c = self.chats[cid]
        now = datetime.datetime.now()
        nid = c.get("next_id", 1)
        c["next_id"] = nid + 1
        ttl = int(c.get("ttl") or 0) if c.get("kind") == "secret" and kind != "sys" else 0
        m = {
            "id": nid, "gid": uuid.uuid4().hex, "kind": kind, "text": text,
            "time": now.strftime("%H:%M"), "date": now.date().isoformat(),
            "quote": "", "quote_author": "", "reply_id": None, "edited": False,
            "forwarded": bool(forwarded_from), "forwarded_from": forwarded_from,
            "sender": sender, "reaction": "", "file": file, "status": "sent",
            "expires_at": (time.time() + ttl) if ttl > 0 else 0,
        }
        if reply:
            m["reply_id"] = reply["id"]
            m["quote"] = oneline(self._preview_text(reply), 120)
            m["quote_author"] = self._author(c, reply)
        return m

    def _author(self, c, m):
        if m["kind"] == "out":
            return "Вы"
        return m.get("sender") or c["name"]

    def _preview_text(self, m):
        if m.get("kind") == "sys":
            return oneline(m.get("text", ""), 200)
        f = m.get("file")
        text = oneline(m.get("text", ""), 200)
        if f:
            mime = str(f.get("mime", ""))
            label = "Фото" if mime.startswith("image/") else ("Файл: " + f.get("name", "файл"))
            return label + (", " + text if text else "")
        return text

    def page_html(self):
        page = PAGE
        for k, v in ICONS.items():
            page = page.replace(f"%%{k}%%", v)
        page = page.replace("%%IG_BADGE%%", IG_VERIFIED_BADGE)
        emoji = "".join(f'<button data-e="{esc(e)}">{e}</button>' for e in EMOJIS)
        return page.replace("%%EMOJIS%%", emoji).replace("%%QWEBCHANNEL%%", load_qwebchannel_js())

    def _verf_badge_for_chat(self, c):
        if c.get("kind") in ("chat", "secret"):
            nick = (c.get("peer_username") or c.get("name") or "").strip().lstrip("@")
            if self.is_verified(nick):
                return IG_VERIFIED_BADGE
        return ""

    def _avatar(self, c, cls=""):
        if c.get("kind") == "saved":
            return f'<div class="avatar avs {cls}">{ICONS["BOOKMARK"]}</div>'
        letters = "".join(w[0] for w in c["name"].split()[:2]).upper() or "?"
        return f'<div class="avatar {c.get("av", "av0")} {cls}">{esc(letters)}</div>'

    def _self_avatar(self, cls=""):
        letters = "".join(w[0] for w in self.display_name.split()[:2]).upper() or "Я"
        return f'<div class="avatar av5 {cls}">{esc(letters)}</div>'

    def _ticks(self, m):
        st = m.get("status", "sent")
        return {"sending": TICK_SENDING, "error": TICK_ERR, "read": TICK_TWO}.get(st, TICK_ONE)

    @staticmethod
    def _fmt_list_time(m):
        try:
            d = datetime.date.fromisoformat(m.get("date", ""))
        except ValueError:
            return m.get("time", "")
        today = datetime.date.today()
        if d == today:
            return m.get("time", "")
        if 0 < (today - d).days < 7:
            return WEEKDAYS[d.weekday()]
        return d.strftime("%d.%m.%y")

    @staticmethod
    def _fmt_date(iso):
        try:
            d = datetime.date.fromisoformat(iso)
        except (ValueError, TypeError):
            return iso or ""
        t = datetime.date.today()
        if d == t:
            return "Сегодня"
        if d == t - datetime.timedelta(days=1):
            return "Вчера"
        s = f"{d.day} {MONTHS[d.month - 1]}"
        return s if d.year == t.year else f"{s} {d.year}"

    def _status(self, c):
        kind = c.get("kind")
        if kind == "saved":
            return "", False
        if kind == "channel":
            return "Канал", False
        if kind == "group":
            n = len(c.get("members", [])) + 1
            tag = "Публичная группа · " if c.get("public") else ""
            return f"{tag}{n} {plural(n, 'участник', 'участника', 'участников')}", False
        if c["name"] in self.blocked_users:
            return "заблокирован(а)", False
        if self.priv_last_seen == "nobody":
            return "был(а) недавно", False
        if self.lan and self.lan.get_peer_endpoint(c["name"]):
            return "в локальной сети (LAN)", True
        if self.ble_mode and self._ble_addr_for(c["name"]):
            return "рядом · Bluetooth", True
        ls = c.get("last_seen", 0)
        if not ls:
            return "был(а) недавно", False
        if datetime.datetime.now().timestamp() - ls < 120:
            return "в сети", True
        dt = datetime.datetime.fromtimestamp(ls)
        if dt.date() == datetime.date.today():
            return f"был(а) в {dt:%H:%M}", False
        return f"был(а) {dt:%d.%m.%y}", False

    def sidebar_html(self):
        if not self.chats:
            return '<div class="empty-list">Чатов пока нет.<br>Откройте меню или воспользуйтесь поиском.</div>'
        order = sorted(self.chats.items(),
                       key=lambda kv: (not kv[1].get("pinned"), -kv[1].get("last_ts", 0)))
        items = []
        for cid, c in order:
            msgs = c["messages"]
            last = msgs[-1] if msgs else None
            active = cid == self.current
            group = c.get("kind") in ("group", "channel")
            secret = c.get("kind") == "secret"
            if c.get("draft", "").strip() and not active:
                preview = f'<span class="pv-draft">Черновик:</span> {esc(oneline(c["draft"]))}'
            elif last:
                prefix = ""
                if last["kind"] != "sys":
                    if group and last["kind"] == "out":
                        prefix = "Вы: "
                    elif group and last.get("sender"):
                        prefix = last["sender"] + ": "
                preview = (f'<span class="pv-name">{esc(prefix)}</span>' if prefix else "") + \
                          esc(self._preview_text(last))
            else:
                preview = "Нет сообщений"
            time_html = ""
            if last:
                ticks = self._ticks(last) if last["kind"] == "out" and c.get("kind") not in ("saved", "channel") else ""
                time_html = ticks + esc(self._fmt_list_time(last))
            unread = c.get("unread", 0)
            if unread:
                right = f'<div class="badge{" muted" if c.get("muted") else ""}">{unread}</div>'
            elif c.get("pinned"):
                right = f'<span class="pin-ic">{ICONS["PIN"]}</span>'
            else:
                right = ""
            mute = f'<span class="mute-ic">{ICONS["MUTE"]}</span>' if c.get("muted") else ""
            lock_ic = f'<span class="sec-ic">{ICONS["LOCK"]}</span>' if secret else ""
            v_badge = self._verf_badge_for_chat(c)
            items.append(
                f'<div class="chat-item{" active" if active else ""}" data-cid="{esc(cid)}">'
                f'{self._avatar(c)}<div class="chat-info">'
                f'<div class="chat-row"><div class="chat-name{" secret" if secret else ""}">{lock_ic}<span class="cname">{esc(c["name"])}</span>{v_badge}{mute}</div>'
                f'<div class="chat-time">{time_html}</div></div>'
                f'<div class="chat-row"><div class="chat-preview">{preview}</div>{right}</div>'
                f'</div></div>')
        return "".join(items)

    def header_html(self):
        c = self.chats.get(self.current)
        if not c:
            return ""
        status, online = self._status(c)
        secret = c.get("kind") == "secret"
        mute = f'<span class="mute-ic">{ICONS["MUTE"]}</span>' if c.get("muted") else ""
        lock_ic = f'<span class="sec-ic">{ICONS["LOCK"]}</span>' if secret else ""
        v_badge = self._verf_badge_for_chat(c)
        return (f'{self._avatar(c, "sm")}<div class="hdr-text">'
                f'<div class="peer-name{" secret" if secret else ""}">{lock_ic}<span>{esc(c["name"])}</span>{v_badge}{mute}</div>'
                f'<div class="peer-status{" online" if online else ""}">{esc(status)}</div></div>')

    def _file_html(self, f, mid):
        path = f.get("path", "")
        if str(f.get("mime", "")).startswith("image/") and os.path.isfile(path):
            src = QUrl.fromLocalFile(path).toString()
            return f'<img class="photo" src="{esc(src)}" data-open="{mid}" onload="imgLoaded()" alt="">'
        missing = "" if os.path.isfile(path) else " · файл не найден"
        return (f'<div class="file" data-open="{mid}"><div class="file-ic">{ICONS["FILE"]}</div>'
                f'<div style="min-width:0"><div class="file-name">{esc(f.get("name", "файл"))}</div>'
                f'<div class="file-size">{fmt_size(f.get("size", 0))}{missing}</div></div></div>')

    def _msg_html(self, c, m, tail, show_sender, gap):
        kind, mid = m["kind"], m["id"]
        if kind == "sys":
            return f'<div class="row sys"><div class="sys-msg">{esc(m.get("text", ""))}</div></div>'
        parts = []
        if show_sender and kind == "in" and m.get("sender"):
            sc = sum(map(ord, m["sender"])) % 7
            v = IG_VERIFIED_BADGE if self.is_verified(m["sender"]) else ""
            parts.append(f'<div class="sender sc{sc}"><span>{esc(m["sender"])}</span>{v}</div>')
        if m.get("forwarded"):
            parts.append(f'<div class="fwd">Переслано от <b>{esc(m.get("forwarded_from") or "?")}</b></div>')
        if m.get("quote") or m.get("reply_id"):
            jump = f' data-jump="{m["reply_id"]}"' if m.get("reply_id") else ""
            parts.append(f'<div class="reply-quote"{jump}><b>{esc(m.get("quote_author") or "Ответ")}</b>'
                         f'<span>{esc(m.get("quote") or "сообщение удалено")}</span></div>')
        if m.get("file"):
            parts.append(self._file_html(m["file"], mid))
        text = m.get("text", "")
        jumbo = not parts and is_emoji_only(text)
        if text:
            parts.append(f'<span class="text">{render_markdown(text)}</span>')
        if m.get("reaction"):
            parts.append(f'<div class="reacts"><span class="react mine" data-mid="{mid}" '
                         f'data-r="{esc(m["reaction"])}">{m["reaction"]} 1</span></div>')
        ticks = self._ticks(m) if kind == "out" and c.get("kind") not in ("saved", "channel") else ""
        edited = "изм." if m.get("edited") else ""
        via = '<span class="via">LAN</span>' if m.get("via") == "lan" else ('<span class="via">BLE</span>' if m.get("via") == "ble" else "")
        exp = float(m.get("expires_at") or 0)
        ttl_html = ""
        if exp > 0:
            rem = max(1, int(exp - time.time()))
            ttl_html = f'<span class="ttl-badge">{ICONS["TIMER"]}{rem}с</span>'
        parts.append(
            f'<div class="meta">{ttl_html}{via}'
            f'{"<span>" + edited + "</span>" if edited else ""}'
            f'<span>{esc(m.get("time", ""))}</span>{ticks}</div>'
        )
        cls = f"message {kind}" + (" tail" if tail else "") + (" jumbo" if jumbo else "")
        return (f'<div class="row {kind}{" gap" if gap else ""}">'
                f'<div class="{cls}" data-mid="{mid}">{"".join(parts)}</div></div>')

    def messages_html(self):
        c = self.chats.get(self.current)
        if not c:
            return ""
        msgs = c["messages"]
        if not msgs:
            return '<div class="empty-chat">Сообщений пока нет. Напишите первым.</div>'
        group = c.get("kind") in ("group", "channel")
        sep = self._unread_sep_id
        rows, last_date = [], None

        def same_run(a, b):
            return (a is not None and b is not None and a["kind"] == b["kind"] and a["kind"] != "sys"
                    and a.get("date") == b.get("date") and a.get("sender", "") == b.get("sender", ""))

        for i, m in enumerate(msgs):
            if m.get("date") != last_date:
                last_date = m.get("date")
                rows.append(f'<div class="date-sep">{esc(self._fmt_date(last_date))}</div>')
            if sep is not None and m["id"] > sep and m["kind"] == "in":
                rows.append('<div class="unread-sep" id="unread-sep">Непрочитанные сообщения</div>')
                sep = None
            prev = msgs[i - 1] if i else None
            nxt = msgs[i + 1] if i + 1 < len(msgs) else None
            first = not same_run(prev, m)
            rows.append(self._msg_html(c, m, tail=not same_run(m, nxt),
                                       show_sender=group and first, gap=first and prev is not None))
        return "".join(rows)

    def _on_loaded(self, ok):
        self.loaded = True

    def _update_title(self):
        n = sum(c.get("unread", 0) for c in self.chats.values() if not c.get("muted"))
        title = "Мессенджер" + (f" ({n})" if n else "")
        self.win.setWindowTitle(title)
        if self.tray:
            self.tray.setToolTip(title)

    def _call_ui_state(self):
        st = self.call_state
        if not st.get("active"):
            return {"active": False}
        peer = st.get("peer", "")
        c_match = next((c for c in self.chats.values() if c.get("name") == peer), None)
        if c_match:
            av_html = self._avatar(c_match, "xl")
        else:
            letters = "".join(w[0] for w in peer.split()[:2]).upper() or "?"
            av_html = f'<div class="avatar av2 xl">{esc(letters)}</div>'
        mode = st.get("state")
        if mode == "outgoing":
            sub = "Исходящий звонок..."
        elif mode == "incoming":
            sub = "Входящий звонок..."
        else:
            elapsed = max(0, int(time.time() - float(st.get("started_at") or time.time())))
            sub = f"{elapsed // 60:02d}:{elapsed % 60:02d}" + (" · Микрофон выключен" if st.get("muted") else "")
        return {
            "active": True,
            "state": mode,
            "peer": peer,
            "verified": self.is_verified(peer),
            "avatar_html": av_html,
            "status_text": sub,
            "muted": bool(st.get("muted")),
        }

    def refresh(self, set_input=False, scroll="keep", focus=False):
        self._update_title()
        if not self.ready:
            return
        self._sync_auth_screen()
        if self.current not in self.chats:
            self.current = None
        c = self.chats.get(self.current)
        lan_cnt = len(self.lan.peers_snapshot()) if self.lan else 0
        sub_txt = f"@{self.username}" if self.username else ""
        if lan_cnt:
            sub_txt += f" · LAN: {lan_cnt}"
        me_html = (
            f'{self._self_avatar("sm")}<div class="me-info">'
            f'<div class="me-name"><span>{esc(self.display_name)}</span>'
            f'{IG_VERIFIED_BADGE if self.is_verified(self.username) else ""}</div>'
            f'<span class="me-sub">{esc(sub_txt)}</span></div>'
        )
        state = {
            "cur": self.current or "",
            "theme": self.user_theme,
            "locked": self.app_locked,
            "has_passcode": bool(self.passcode),
            "me": me_html,
            "bleLabel": "Bluetooth: вкл." if self.ble_mode else "Bluetooth: выкл.",
            "themeLabel": "Дневной режим" if self.user_theme == "dark" else "Ночной режим",
            "mic_muted": bool(self.call_mgr.mic_muted),
            "call": self._call_ui_state(),
            "sidebar": self.sidebar_html(),
            "input": None,
            "scroll": scroll,
            "focus": focus,
            "compact": self.compact_mode,
            "wall": self.wallpaper,
            "accent": self.accent_color,
            "font_size": self.font_size,
            "radius": self.bubble_radius,
            "settings": {"send_on_enter": self.send_on_enter, "save_drafts": self.save_drafts},
        }
        if c:
            pm = self._find_msg(self.current, c.get("pinned_msg"))
            bar = None
            em = self._find_msg(self.current, self.editing_id)
            rm = self._find_msg(self.current, self.reply_to_id)
            if em:
                bar = {"title": "Редактирование", "text": self._preview_text(em), "icon": ICONS["EDIT"], "mid": em["id"]}
            elif rm:
                bar = {"title": "В ответ " + self._author(c, rm), "text": self._preview_text(rm),
                       "icon": ICONS["REPLY"], "mid": rm["id"]}
            is_secret = c.get("kind") == "secret"
            ttl = int(c.get("ttl") or 0)
            state.update({
                "header": self.header_html(),
                "msgs": self.messages_html(),
                "bar": bar,
                "pinned": {"mid": pm["id"], "text": self._preview_text(pm)} if pm else None,
                "is_secret": is_secret,
                "ttl_short": fmt_ttl(ttl) if ttl > 0 else "",
            })
            if set_input:
                state["input"] = em["text"] if em else c.get("draft", "")
        self.page().runJavaScript("applyState(%s);" % json.dumps(state))

    def dispatch(self, cmd, payload):
        try:
            data = json.loads(payload)
        except ValueError:
            data = {}
        if not isinstance(data, dict):
            data = {}
        fn = getattr(self, "act_" + str(cmd), None)
        if fn:
            QTimer.singleShot(0, lambda: fn(data))

    def act_global_search(self, d):
        q = str(d.get("q") or "").strip().lower()
        if not q:
            return
        res = {"chats": [], "groups": [], "channels": [], "messages": []}
        presets = [
            ("pub_grp_general", "Общий чат", "group", True, "Публичная группа · открыта всем"),
            ("pub_grp_dev", "Разработчики", "group", True, "Публичная группа · код и архитектура"),
            ("pub_ch_news", "Новости проекта", "channel", True, "Канал · объявления и релизы"),
        ]
        for cid, name, kind, is_pub, desc in presets:
            if cid not in self.chats:
                self.chats[cid] = {
                    "name": name, "kind": kind, "public": is_pub,
                    "description": desc, "messages": [], "last_ts": 0
                }
                self._migrate_chat(cid, self.chats[cid])
        for cid, c in self.chats.items():
            if cid == SAVED_ID:
                continue
            cname = c.get("name", "")
            desc = c.get("description", "")
            kind = c.get("kind", "chat")
            hay = f"{cname} {c.get('peer_username', '')} {desc}".lower()
            entry = {
                "cid": cid,
                "name": cname,
                "avatar": self._avatar(c, "sm"),
                "verified": self.is_verified(c.get("peer_username") or cname),
                "sub": desc or self._status(c)[0],
            }
            if q in hay:
                if kind == "channel":
                    res["channels"].append(entry)
                elif kind == "group" or c.get("public"):
                    res["groups"].append(entry)
                else:
                    res["chats"].append(entry)
            for m in reversed(c.get("messages", [])):
                if m.get("kind") == "sys":
                    continue
                txt = m.get("text", "")
                if q in txt.lower():
                    res["messages"].append({
                        "cid": cid,
                        "mid": m["id"],
                        "chat_name": cname,
                        "time": m.get("time", ""),
                        "text": oneline(txt, 100),
                    })
                    if len(res["messages"]) >= 25:
                        break
        self.page().runJavaScript(f"renderGlobalSearch({json.dumps(res, ensure_ascii=False)});")

    def act_jump_search(self, d):
        cid = d.get("cid")
        mid = d.get("mid")
        if cid in self.chats:
            self.open_chat(cid)
            if mid is not None:
                QTimer.singleShot(120, lambda: self.page().runJavaScript(f"jump({int(mid)});"))

    def act_toggle_mic(self, d):
        new_muted = not self.call_mgr.mic_muted
        self.call_mgr.set_muted(new_muted)
        self.call_state["muted"] = new_muted
        self.refresh()

    def act_start_call(self, d):
        cid = d.get("cid") or self.current
        c = self.chats.get(cid)
        if not c or c.get("kind") not in ("chat", "secret"):
            self.show_info("Звонок", "Выберите личный или секретный чат для звонка.")
            return
        if self.call_state.get("active"):
            return
        peer = (c.get("peer_username") or c.get("name") or "").strip().lstrip("@")
        call_id = uuid.uuid4().hex[:12]
        self.call_state = {
            "active": True,
            "state": "outgoing",
            "peer": peer,
            "cid": cid,
            "call_id": call_id,
            "started_at": time.time(),
            "muted": bool(self.call_mgr.mic_muted),
        }
        self.call_mgr.send_signal(peer, "invite", call_id)
        self.refresh()

    def act_accept_call(self, d):
        if not self.call_state.get("active") or self.call_state.get("state") != "incoming":
            return
        peer = self.call_state.get("peer", "")
        call_id = self.call_state.get("call_id", "")
        self.call_state["state"] = "connected"
        self.call_state["started_at"] = time.time()
        self.call_mgr.send_signal(peer, "accept", call_id)
        self.call_mgr.start_audio_stream(peer, call_id)
        self.refresh()

    def act_hangup_call(self, d):
        if not self.call_state.get("active"):
            return
        peer = self.call_state.get("peer", "")
        call_id = self.call_state.get("call_id", "")
        action = "reject" if self.call_state.get("state") == "incoming" else "hangup"
        self.call_mgr.send_signal(peer, action, call_id)
        self.call_mgr.stop_audio_stream()
        self.call_state = {
            "active": False, "state": "idle", "peer": "", "cid": "",
            "call_id": "", "started_at": 0.0, "muted": self.call_mgr.mic_muted,
        }
        self.refresh()

    def _tick_call_timer(self):
        if self.call_state.get("active") and self.call_state.get("state") == "connected" and self.ready:
            self.refresh()

    def _handle_call_signal(self, pkt):
        action = pkt.get("action")
        sender = str(pkt.get("from") or "").strip().lstrip("@")
        call_id = str(pkt.get("call_id") or "")
        if not sender or sender.lower() == self.username.lower():
            return
        if action == "invite" and not self.call_state.get("active"):
            cid = self.find_by_name(sender, "chat") or self.create_chat(sender)
            self.call_state = {
                "active": True,
                "state": "incoming",
                "peer": sender,
                "cid": cid,
                "call_id": call_id,
                "started_at": time.time(),
                "muted": bool(self.call_mgr.mic_muted),
            }
            self.refresh()
        elif action == "accept" and self.call_state.get("active") and self.call_state.get("call_id") == call_id:
            self.call_state["state"] = "connected"
            self.call_state["started_at"] = time.time()
            self.call_mgr.start_audio_stream(sender, call_id)
            self.refresh()
        elif action in ("hangup", "reject") and self.call_state.get("active") and self.call_state.get("call_id") == call_id:
            self.call_mgr.stop_audio_stream()
            self.call_state = {
                "active": False, "state": "idle", "peer": "", "cid": "",
                "call_id": "", "started_at": 0.0, "muted": self.call_mgr.mic_muted,
            }
            self.refresh()

    def _on_call_audio_chunk(self, from_nick, b64_pcm):
        if self.call_state.get("active") and self.call_state.get("state") == "connected":
            self.call_mgr.play_audio_b64(b64_pcm)

    def act_lan_peers(self, d):
        snap = self.lan.peers_snapshot()
        if not snap:
            self.show_info("Локальная сеть (LAN)", "Устройства поблизости пока не обнаружены.")
            return
        items = []
        for idx, p in enumerate(snap.values()):
            items.append({
                "type": "item",
                "id": f"lan_{idx}",
                "label": f"@{p['nick']} ({p['ip']}:{p['port']})"
            })
        peer_list = list(snap.values())

        def chosen(dd):
            ident = dd.get("id", "")
            if ident.startswith("lan_"):
                i = int(ident.split("_")[1])
                if 0 <= i < len(peer_list):
                    p = peer_list[i]
                    cid = self.find_by_name(p["nick"], "chat") or self.create_chat(p["nick"])
                    self.chats[cid]["lan_ip"] = p["ip"]
                    self.chats[cid]["lan_port"] = p["port"]
                    self.open_chat(cid)

        self.show_context_menu(items, d.get("x", 120), d.get("y", 120), chosen)

    def _on_lan_packet(self, pkt, ip):
        if not isinstance(pkt, dict):
            return
        to = str(pkt.get("to") or "").strip().lstrip("@")
        if to and self.username and to.lower() != self.username.lower():
            return
        kind = pkt.get("kind")
        if kind == "call_signal":
            self._handle_call_signal(pkt)
            return
        if kind == "call_audio":
            self._on_call_audio_chunk(pkt.get("from", ""), pkt.get("pcm", ""))
            return
        sender = str(pkt.get("from") or "").strip().lstrip("@")
        if sender:
            cid = self.find_by_name(sender, "chat")
            if cid:
                self.chats[cid]["lan_ip"] = ip
                self.chats[cid]["lan_port"] = int(pkt.get("tcp_port") or LAN_TCP_PORT)
                if self._on_net_message(pkt, via="lan"):
                    self.save_data()
                    self.refresh()

    def ask_text(self, title, label, default, callback):
        self._pending_modal = callback
        self.page().runJavaScript(
            f"showPrompt({json.dumps(title, ensure_ascii=False)},"
            f"{json.dumps(label, ensure_ascii=False)},"
            f"{json.dumps(default or '', ensure_ascii=False)},'ask_text_result');")

    def ask_confirm(self, title, text, callback, danger=True):
        self._pending_modal = callback
        self.page().runJavaScript(
            f"showConfirm({json.dumps(title, ensure_ascii=False)},"
            f"{json.dumps(text, ensure_ascii=False)},'ask_confirm_result',"
            f"{'true' if danger else 'false'});")

    def show_info(self, title, text, callback=None):
        self._pending_modal = callback
        self.page().runJavaScript(
            f"showInfo({json.dumps(title, ensure_ascii=False)},"
            f"{json.dumps(text, ensure_ascii=False)},"
            f"{repr('ask_info_result') if callback else 'null'});")

    def show_context_menu(self, items, x, y, callback):
        self._pending_ctx = callback
        self.page().runJavaScript(
            f"showContextMenu({json.dumps(items, ensure_ascii=False)},{int(x)},{int(y)});")

    def act_ask_text_result(self, d):
        cb = self._pending_modal
        self._pending_modal = None
        if cb:
            cb(None if d.get("cancelled") else d.get("value"))

    def act_ask_confirm_result(self, d):
        cb = self._pending_modal
        self._pending_modal = None
        if cb:
            cb(not d.get("cancelled") and bool(d.get("value")))

    def act_ask_info_result(self, d):
        cb = self._pending_modal
        self._pending_modal = None
        if cb:
            cb()

    def act_ctx_choice(self, d):
        cb = self._pending_ctx
        self._pending_ctx = None
        if cb:
            cb(d)

    def act_lock_now(self, d):
        if self.passcode:
            self.app_locked = True
            self.refresh()

    def act_unlock(self, d):
        if str(d.get("code") or "") == self.passcode:
            self.app_locked = False
            self.refresh(focus=True)
        else:
            self.page().runJavaScript("unlockFailed();")

    def act_ready(self, d):
        self.ready = True
        self._sync_auth_screen()
        self.check_verification_async("admin")
        if self.username:
            self.check_verification_async(self.username)
        self.refresh(set_input=True, scroll="bottom")

    def act_send(self, d):
        self._do_send(str(d.get("text", "")))

    def act_draft(self, d):
        if not self.save_drafts:
            return
        cid = d.get("cid")
        if cid in self.chats and not (self.editing_id and cid == self.current):
            self.chats[cid]["draft"] = str(d.get("text", ""))
            self._dirty = True

    def act_open(self, d):
        self.open_chat(d.get("cid"))

    def act_saved(self, d):
        self._ensure_saved_chat()
        self.open_chat(SAVED_ID)

    def act_back(self, d):
        self.current = None
        self.reply_to_id = self.editing_id = None
        self.refresh()

    def act_cancel(self, d):
        was_edit = self.editing_id is not None
        self.reply_to_id = self.editing_id = None
        self.refresh(set_input=was_edit, focus=True)

    def act_reply(self, d):
        m = self._find_msg(self.current, d.get("mid"))
        if m and m.get("kind") != "sys":
            self.reply_to_id, self.editing_id = d["mid"], None
            self.refresh(set_input=True, focus=True)

    def act_edit_last(self, d):
        c = self.chats.get(self.current)
        if not c:
            return
        for m in reversed(c["messages"]):
            if m["kind"] == "out" and m.get("text") and not m.get("forwarded"):
                self._start_edit(m["id"])
                return

    def act_react(self, d):
        m = self._find_msg(self.current, d.get("mid"))
        if m and m.get("kind") != "sys":
            r = str(d.get("r", ""))
            m["reaction"] = "" if m.get("reaction") == r else r
            self.save_data()
            self.refresh()

    def act_unpin(self, d):
        c = self.chats.get(self.current)
        if not c:
            return
        c["pinned_msg"] = None
        self.save_data()
        self.refresh()

    def act_open_file(self, d):
        m = self._find_msg(self.current, d.get("mid"))
        f = m and m.get("file")
        if f and os.path.isfile(f.get("path", "")):
            QDesktopServices.openUrl(QUrl.fromLocalFile(f["path"]))
        elif f:
            self.show_info("Файл", "Файл не найден на диске.")

    def act_attach(self, d):
        if not self.current:
            return
        paths, _ = QFileDialog.getOpenFileNames(self, "Отправить файлы")
        self.attach_paths(paths)

    def act_newchat(self, d):
        def done(raw):
            if not raw:
                return
            ok, clean = validate_nick(raw)
            if not ok:
                self.show_info("Ошибка ника", clean)
                return
            self.check_verification_async(clean)
            self.open_chat(self.find_by_name(clean, "chat") or self.create_chat(clean))

        self.ask_text("Новый чат", "Ник собеседника (3–24 символа: a-z, 0-9, _):", "", done)

    def act_newsecret(self, d):
        def done(raw):
            if not raw:
                return
            ok, clean = validate_nick(raw)
            if not ok:
                self.show_info("Ошибка ника", clean)
                return
            self.check_verification_async(clean)
            cid = self.find_by_name(clean, "secret")
            if not cid:
                cid = self.create_chat(clean, kind="secret")
            c = self.chats[cid]
            self._init_secret_keys(c)
            if self.secret_default_self_destruct:
                c["ttl"] = 60
            self.save_data()
            self.open_chat(cid)

        self.ask_text("Новый секретный чат", "Ник собеседника (3–24 символа: a-z, 0-9, _):", "", done)

    def act_secret_ttl(self, d):
        c = self.chats.get(self.current)
        if not c or c.get("kind") != "secret":
            return
        options = [
            ("ttl_0", "Выключить таймер"),
            ("ttl_5", "5 секунд"),
            ("ttl_15", "15 секунд"),
            ("ttl_60", "1 минута"),
            ("ttl_3600", "1 час"),
        ]
        cur_ttl = int(c.get("ttl") or 0)
        items = [{"type": "item", "id": k, "label": ("✓ " if int(k.split("_")[1]) == cur_ttl else "  ") + lbl}
                 for k, lbl in options]

        def chosen(dd):
            val = dd.get("id", "")
            if not val.startswith("ttl_"):
                return
            sec = int(val.split("_")[1])
            c["ttl"] = sec
            self._add_sys_msg(self.current, "Таймер выключен." if sec == 0 else f"Таймер самоуничтожения: {fmt_ttl(sec)}")
            ctrl = self._make_msg(self.current, "out", f"[TTL:{sec}]")
            self._deliver(self.current, ctrl, control_ttl=sec)
            self.save_data()
            self.refresh()

        self.show_context_menu(items, d.get("x", 500), d.get("y", 60), chosen)

    def act_newgroup(self, d):
        def on_name(name):
            if not name or not name.strip():
                return
            name = name.strip()
            cid = self.find_by_name(name, "group") or self.create_chat(name, members=[], kind="group")
            self.chats[cid]["public"] = True
            self.save_data()
            self.open_chat(cid)

        self.ask_text("Создать публичную группу", "Название группы:", "", on_name)

    def act_newchannel(self, d):
        def on_name(name):
            if not name or not name.strip():
                return
            name = name.strip()
            cid = self.find_by_name(name, "channel") or self.create_chat(name, members=[], kind="channel")
            self.chats[cid]["public"] = True
            self.save_data()
            self.open_chat(cid)

        self.ask_text("Создать канал", "Название канала:", "", on_name)

    def act_contacts(self, d):
        lst = [
            {
                "cid": cid,
                "name": c["name"],
                "verified": self.is_verified(c.get("peer_username") or c["name"]),
            }
            for cid, c in sorted(self.chats.items(), key=lambda kv: kv[1]["name"].lower())
            if c.get("kind") == "chat"
        ]
        self.page().runJavaScript(f"showContacts({json.dumps(lst, ensure_ascii=False)});")

    def act_contact_new(self, d):
        def done(raw):
            if not raw:
                return
            ok, clean = validate_nick(raw)
            if not ok:
                self.show_info("Ошибка ника", clean)
                return
            if self.find_by_name(clean, "chat"):
                self.show_info("Контакты", "Такой контакт уже есть.")
                return
            self.check_verification_async(clean)
            self.create_chat(clean)
            self.save_data()
            self.refresh()
            self.act_contacts({})

        self.ask_text("Новый контакт", "Ник (3–24 символа: a-z, 0-9, _):", "", done)

    def act_contact_delete(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        if not c:
            return

        def done(ok):
            if ok:
                del self.chats[cid]
                if self.current == cid:
                    self.current = None
                self.save_data()
                self.refresh()
                self.act_contacts({})

        self.ask_confirm("Удалить контакт", f"Удалить «{c['name']}» и историю переписки?", done)

    def act_theme(self, d):
        self.user_theme = "light" if self.user_theme == "dark" else "dark"
        self.save_data()
        self.refresh()

    def act_settings(self, d):
        tab = str(d.get("tab") or "profile")
        data = {
            "first_name": self.first_name, "last_name": self.last_name,
            "username": self.username, "user_bio": self.user_bio,
            "priv_last_seen": self.priv_last_seen, "priv_profile": self.priv_profile,
            "priv_groups": self.priv_groups, "passcode": self.passcode,
            "blocked_users": self.blocked_users,
            "secret_default_self_destruct": self.secret_default_self_destruct,
            "user_theme": self.user_theme, "ble_mode": self.ble_mode,
            "accent_color": self.accent_color, "font_size": self.font_size,
            "wallpaper": self.wallpaper, "compact_mode": self.compact_mode,
            "bubble_radius": self.bubble_radius,
            "notify_on": self.notify_on, "notify_sound": self.notify_sound,
            "send_on_enter": self.send_on_enter, "save_drafts": self.save_drafts,
            "data_dir": BASE_DIR,
        }
        self.page().runJavaScript(f"showSettings({json.dumps(data, ensure_ascii=False)},{json.dumps(tab)});")

    def act_save_settings(self, d):
        raw_nick = str(d.get("username") or "").strip()
        if raw_nick and raw_nick.lstrip("@").lower() != self.username.lower():
            self.show_info("Ник", "Ник закреплён за аккаунтом на сервере и не меняется.")
            return
        self.first_name = str(d.get("first_name") or "").strip() or self.first_name
        self.last_name = str(d.get("last_name") or "").strip()
        self.user_bio = str(d.get("user_bio") or "").strip()
        self.priv_last_seen = str(d.get("priv_last_seen") or "all")
        self.priv_profile = str(d.get("priv_profile") or "all")
        self.priv_groups = str(d.get("priv_groups") or "all")
        self.passcode = str(d.get("passcode") or "").strip()
        self.secret_default_self_destruct = bool(d.get("secret_default_self_destruct"))
        self.user_theme = "light" if d.get("user_theme") == "light" else "dark"
        want_ble = bool(d.get("ble_mode"))
        self.accent_color = str(d.get("accent_color") or "#5288c1")
        self.font_size = str(d.get("font_size") or "md")
        wp = str(d.get("wallpaper") or "0")
        self.wallpaper = wp if wp in ("0", "1") else "0"
        self.compact_mode = bool(d.get("compact_mode"))
        self.bubble_radius = str(d.get("bubble_radius") or "md")
        self.notify_on = bool(d.get("notify_on"))
        self.notify_sound = bool(d.get("notify_sound"))
        self.send_on_enter = bool(d.get("send_on_enter", True))
        self.save_drafts = bool(d.get("save_drafts", True))
        self.save_data()
        self.refresh()
        if want_ble != self.ble_mode:
            self.act_toggle_ble({})

    def act_my_profile(self, d):
        full = f"{self.first_name} {self.last_name}".strip()
        payload = {
            "is_self": True,
            "avatar_html": self._self_avatar("lg"),
            "display_name": self.display_name,
            "full_name": full,
            "username": self.username,
            "verified": self.is_verified(self.username),
            "bio": self.user_bio or "Не указано",
            "status": "активен",
            "stats": f"Чатов: {len(self.chats)}",
        }
        self.page().runJavaScript(f"showProfileModal({json.dumps(payload, ensure_ascii=False)});")

    def act_open_profile(self, d):
        cid = d.get("cid") or self.current
        c = self.chats.get(cid)
        if not c:
            return
        kind = c.get("kind")
        if kind == "saved":
            self.act_my_profile({})
            return
        if kind in ("group", "channel"):
            self.act_manage_group({"cid": cid})
            return
        nick = (c.get("peer_username") or c["name"] or "").strip().lstrip("@")
        is_secret = kind == "secret"
        payload = {
            "is_self": False,
            "cid": cid,
            "avatar_html": self._avatar(c, "lg"),
            "display_name": c["name"],
            "username": nick,
            "verified": self.is_verified(nick),
            "bio": c.get("peer_bio") or "",
            "status": self._status(c)[0],
            "is_secret": is_secret,
            "fingerprint": key_fingerprint_emojis(self._secret_key_bytes(c)) if is_secret else "",
            "ttl_label": fmt_ttl(c.get("ttl", 0)),
            "stats": f"Сообщений: {len(c['messages'])}",
            "can_block": True,
            "is_blocked": c["name"] in self.blocked_users,
            "block_target": c["name"],
        }
        self.page().runJavaScript(f"showProfileModal({json.dumps(payload, ensure_ascii=False)});")

    def act_toggle_block(self, d):
        target = str(d.get("target") or "").strip()
        if not target:
            return
        if target in self.blocked_users:
            self.blocked_users.remove(target)
        else:
            self.blocked_users.append(target)
        self.save_data()
        self.refresh()
        if d.get("refresh_settings"):
            self.act_settings({"tab": "privacy"})

    def act_info(self, d):
        if self.current:
            self.act_open_profile({"cid": self.current})

    def act_manage_group(self, d):
        cid = d.get("cid") or self.current
        c = self.chats.get(cid)
        if not c or c.get("kind") not in ("group", "channel"):
            return
        me = self.network_id
        owner = c.get("owner") or me
        admins = set(c.get("admins", []))
        members_ui = [{
            "name": f"{self.display_name} (@{me})" if me else self.display_name,
            "raw": me, "is_self": True,
            "role": "owner" if owner == me else ("admin" if me in admins else "member")
        }]
        for m in c.get("members", []):
            if m == me:
                continue
            role = "owner" if m == owner else ("admin" if m in admins else "member")
            members_ui.append({"name": m, "raw": m, "is_self": False, "role": role})
        payload = {
            "cid": cid,
            "kind": c.get("kind"),
            "name": c["name"],
            "description": c.get("description", ""),
            "is_owner": True,
            "is_admin": True,
            "only_admins_edit": bool(c.get("only_admins_edit")),
            "only_admins_pin": bool(c.get("only_admins_pin")),
            "allow_media": bool(c.get("allow_media", True)),
            "members": members_ui,
        }
        self.page().runJavaScript(f"showGroupModal({json.dumps(payload, ensure_ascii=False)});")

    def act_group_save(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        if not c or c.get("kind") not in ("group", "channel"):
            return
        new_name = str(d.get("name") or "").strip()
        if new_name:
            c["name"] = new_name
        c["description"] = str(d.get("description") or "").strip()
        c["only_admins_edit"] = bool(d.get("only_admins_edit"))
        c["only_admins_pin"] = bool(d.get("only_admins_pin"))
        c["allow_media"] = bool(d.get("allow_media", True))
        self.save_data()
        self.refresh()

    def act_group_add_member(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        ok, member = validate_nick(d.get("member"))
        if not c or not ok:
            if not ok:
                self.show_info("Ошибка ника", member)
            return
        if member not in c.get("members", []):
            c["members"].append(member)
        self.save_data()
        self.refresh()
        self.act_manage_group({"cid": cid})

    def act_group_toggle_admin(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        member = str(d.get("member") or "")
        if not c or not member:
            return
        admins = c.setdefault("admins", [])
        if member in admins:
            admins.remove(member)
        else:
            admins.append(member)
        self.save_data()
        self.refresh()
        self.act_manage_group({"cid": cid})

    def act_group_kick(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        member = str(d.get("member") or "")
        if not c or not member:
            return
        c["members"] = [x for x in c.get("members", []) if x != member]
        c["admins"] = [x for x in c.get("admins", []) if x != member]
        self.save_data()
        self.refresh()
        self.act_manage_group({"cid": cid})

    def act_group_leave(self, d):
        cid = d.get("cid")
        if cid in self.chats:
            del self.chats[cid]
            if self.current == cid:
                self.current = None
            self.save_data()
            self.refresh()

    def act_export_data(self, d):
        dest, _ = QFileDialog.getSaveFileName(self, "Экспорт данных", "messenger_export.json", "JSON (*.json)")
        if not dest:
            return
        try:
            with open(dest, "w", encoding="utf-8") as f:
                json.dump({"chats": self.chats}, f, ensure_ascii=False, indent=1)
            self.show_info("Экспорт", f"Сохранено в:\n{dest}")
        except OSError as e:
            self.show_info("Экспорт", str(e))

    def act_open_data_dir(self, d):
        QDesktopServices.openUrl(QUrl.fromLocalFile(BASE_DIR))

    def act_clear_all_data(self, d):
        def done(ok):
            if not ok:
                return
            self.chats = {}
            self.current = None
            self._ensure_saved_chat()
            self.save_data()
            self.refresh(set_input=True)

        self.ask_confirm("Удалить все чаты", "Удалить все сообщения и чаты?", done)

    def act_about(self, d):
        self.show_info(
            "Возможности клиента",
            "• Регистрация и авторизация с валидацией ника (a-z, 0-9, _, 3–24)\n"
            "• Проверка верификации через check-verf.php (синяя галочка в стиле Instagram)\n"
            "• Поиск по пользователям, сообщениям, публичным группам и каналам\n"
            "• Прямое общение по локальной сети (LAN клиент -> клиент)\n"
            "• HTTP / HTTPS звонки в стиле Skype с отключением микрофона"
        )

    def act_chat_menu(self, d):
        if self.current:
            self.show_chat_menu(self.current, in_chat=True, x=d.get("x", 400), y=d.get("y", 60))

    def act_ctx_chat(self, d):
        if d.get("cid") in self.chats:
            self.show_chat_menu(d["cid"], x=d.get("x", 200), y=d.get("y", 200))

    def act_ctx_msg(self, d):
        self.show_msg_menu(d.get("mid"), str(d.get("sel", "")), x=d.get("x", 400), y=d.get("y", 300))

    def find_by_name(self, name, kind):
        for cid, c in self.chats.items():
            if c["name"] == name and c.get("kind") == kind:
                return cid
        return None

    def create_chat(self, name, members=None, kind=None):
        if kind is None:
            kind = "group" if members is not None else "chat"
        existing = self.find_by_name(name, kind)
        if existing:
            return existing
        n = 1
        while f"{kind}_{n}" in self.chats:
            n += 1
        cid = f"{kind}_{n}"
        self.chats[cid] = {
            "name": name, "kind": kind, "members": members or [],
            "owner": self.network_id if kind in ("group", "channel") else "",
            "av": AV_COLORS[len(self.chats) % len(AV_COLORS)], "messages": [],
            "last_ts": datetime.datetime.now().timestamp(),
        }
        self._migrate_chat(cid, self.chats[cid])
        if kind == "secret":
            self._init_secret_keys(self.chats[cid])
        if kind == "chat":
            self.check_verification_async(name)
        return cid

    def open_chat(self, cid):
        if cid not in self.chats:
            return
        if cid == self.current:
            self.refresh(scroll="bottom", focus=True)
            return
        c = self.chats[cid]
        latest = c["messages"][-1]["id"] if c["messages"] else 0
        prev = c.get("last_read_id", 0)
        self._unread_sep_id = prev if c.get("unread") and prev < latest else None
        c["last_read_id"] = latest
        c["unread"] = 0
        self.current = cid
        self.reply_to_id = self.editing_id = None
        self.save_data()
        self.refresh(set_input=True, scroll="unread" if self._unread_sep_id is not None else "bottom", focus=True)

    def delete_chat(self, cid):
        c = self.chats.get(cid)
        if not c:
            return

        def done(ok):
            if ok:
                del self.chats[cid]
                if self.current == cid:
                    self.current = None
                    self.reply_to_id = self.editing_id = None
                self.save_data()
                self.refresh()

        self.ask_confirm("Удаление", f"Удалить чат «{c['name']}»?", done)

    def _clear_history(self, cid):
        c = self.chats.get(cid)
        if not c:
            return

        def done(ok):
            if not ok:
                return
            c["messages"] = []
            c["pinned_msg"] = None
            c["unread"] = 0
            if cid == self.current:
                self.reply_to_id = self.editing_id = None
            self.save_data()
            self.refresh(set_input=cid == self.current)

        self.ask_confirm("Очистить историю", f"Удалить сообщения в «{c['name']}»?", done)

    def _toggle(self, cid, key):
        if cid in self.chats:
            self.chats[cid][key] = not self.chats[cid].get(key)
            self.save_data()
            self.refresh()

    def _set_unread(self, cid, unread):
        c = self.chats.get(cid)
        if c:
            c["unread"] = 1 if unread else 0
            if not unread and c["messages"]:
                c["last_read_id"] = c["messages"][-1]["id"]
            self.save_data()
            self.refresh()

    def show_chat_menu(self, cid, in_chat=False, x=200, y=200):
        c = self.chats.get(cid)
        if not c:
            return
        items = []
        if in_chat:
            items.append({"type": "item", "id": "search", "label": "Поиск по чату"})
        if c.get("kind") in ("chat", "secret"):
            items.append({"type": "item", "id": "call", "label": "Позвонить (HTTP/HTTPS)"})
        if c.get("kind") in ("group", "channel"):
            items.append({"type": "item", "id": "manage_group", "label": "Управление"})
        else:
            items.append({"type": "item", "id": "profile", "label": "Профиль"})
        if c.get("kind") == "secret":
            items.append({"type": "item", "id": "ttl", "label": f"Таймер ({fmt_ttl(c.get('ttl', 0))})"})
        items.append({"type": "item", "id": "pin", "label": "Открепить" if c.get("pinned") else "Закрепить"})
        if c.get("kind") not in ("saved", "channel"):
            items.append({"type": "item", "id": "mute",
                          "label": "Включить уведомления" if c.get("muted") else "Выключить уведомления"})
        items.append({"type": "sep"})
        items.append({"type": "item", "id": "clear", "label": "Очистить историю"})
        items.append({"type": "item", "id": "delete", "label": "Удалить чат"})

        def handler(d):
            k = d.get("id")
            if k == "search":
                self.page().runJavaScript("openSearch()")
            elif k == "call":
                self.act_start_call({"cid": cid})
            elif k == "profile":
                self.act_open_profile({"cid": cid})
            elif k == "manage_group":
                self.act_manage_group({"cid": cid})
            elif k == "ttl":
                self.act_secret_ttl({"x": x, "y": y})
            elif k == "pin":
                self._toggle(cid, "pinned")
            elif k == "mute":
                self._toggle(cid, "muted")
            elif k == "clear":
                self._clear_history(cid)
            elif k == "delete":
                self.delete_chat(cid)

        self.show_context_menu(items, x, y, handler)

    def show_msg_menu(self, mid, selection="", x=400, y=300):
        c = self.chats.get(self.current)
        m = self._find_msg(self.current, mid)
        if not m or m.get("kind") == "sys":
            return
        cid = self.current
        is_secret = c.get("kind") == "secret"
        items = [{"type": "reactions", "reactions": REACTIONS}]
        items.append({"type": "item", "id": "reply", "label": "Ответить"})
        if m["kind"] == "out" and m.get("text") and not m.get("forwarded"):
            items.append({"type": "item", "id": "edit", "label": "Изменить"})
        items.append({"type": "item", "id": "pin",
                      "label": "Открепить" if c.get("pinned_msg") == mid else "Закрепить"})
        items.append({"type": "sep"})
        if selection.strip():
            items.append({"type": "item", "id": "copy_sel", "label": "Копировать выделенное"})
        if m.get("text"):
            items.append({"type": "item", "id": "copy", "label": "Копировать текст"})
        if m.get("file"):
            items.append({"type": "item", "id": "open_file", "label": "Открыть файл"})
        if not is_secret:
            items.append({"type": "item", "id": "save_file", "label": "Сохранить как..."})
        if not is_secret:
            items.append({"type": "item", "id": "forward", "label": "Переслать..."})
        if m.get("status") == "error":
            items.append({"type": "item", "id": "retry", "label": "Отправить повторно"})
        items.append({"type": "sep"})
        items.append({"type": "item", "id": "delete", "label": "Удалить"})

        def handler(d):
            k = d.get("id")
            if k == "react":
                self.act_react({"mid": mid, "r": d.get("r")})
            elif k == "reply":
                self.act_reply({"mid": mid})
            elif k == "edit":
                self._start_edit(mid)
            elif k == "pin":
                self._toggle_pin_msg(cid, mid)
            elif k == "copy_sel":
                QApplication.clipboard().setText(selection)
            elif k == "copy":
                QApplication.clipboard().setText(m.get("text", ""))
            elif k == "open_file":
                self.act_open_file({"mid": mid})
            elif k == "save_file":
                self._save_file_as(m)
            elif k == "forward":
                self._forward_message(mid)
            elif k == "retry":
                self._retry(cid, mid)
            elif k == "delete":
                self._delete_message(cid, mid)

        self.show_context_menu(items, x, y, handler)

    def _do_send(self, text):
        cid = self.current
        c = self.chats.get(cid)
        text = text.replace("\x00", "").rstrip()
        if not c or not text.strip():
            return
        if self.editing_id is not None:
            m = self._find_msg(cid, self.editing_id)
            self.editing_id = None
            if m and m["text"] != text:
                m["text"] = text
                m["edited"] = True
                self.save_data()
                self.refresh(set_input=True, focus=True)
            return
        msg = self._make_msg(cid, "out", text, reply=self._find_msg(cid, self.reply_to_id))
        self._push_out(cid, msg)
        c["draft"] = ""
        self.reply_to_id = None
        self.save_data()
        self.refresh(set_input=True, scroll="bottom", focus=True)

    def _push_out(self, cid, msg):
        c = self.chats[cid]
        if c.get("kind") in ("saved", "group", "channel"):
            msg["status"] = "read"
        else:
            msg["status"] = "sending"
        c["messages"].append(msg)
        c["last_ts"] = datetime.datetime.now().timestamp()
        c["last_read_id"] = msg["id"]
        if c.get("kind") in ("chat", "secret"):
            self._deliver(cid, msg)

    def attach_paths(self, paths):
        cid = self.current
        if not cid or cid not in self.chats:
            return
        reply = self._find_msg(cid, self.reply_to_id)
        sent = False
        for p in paths:
            if not p or not os.path.isfile(p):
                continue
            name = os.path.basename(p)
            dest = os.path.join(MEDIA_DIR, f"{uuid.uuid4().hex[:8]}_{name}")
            try:
                shutil.copy2(p, dest)
            except OSError:
                continue
            f = {"name": name, "path": dest, "size": os.path.getsize(dest),
                 "mime": mimetypes.guess_type(name)[0] or "application/octet-stream"}
            self._push_out(cid, self._make_msg(cid, "out", "", reply=reply, file=f))
            reply, sent = None, True
        if sent:
            self.reply_to_id = None
            self.save_data()
            self.refresh(scroll="bottom")

    def _start_edit(self, mid):
        m = self._find_msg(self.current, mid)
        if m and m["kind"] == "out" and m.get("text"):
            self.editing_id, self.reply_to_id = mid, None
            self.refresh(set_input=True, focus=True)

    def _toggle_pin_msg(self, cid, mid):
        c = self.chats.get(cid)
        if not c:
            return
        c["pinned_msg"] = None if c.get("pinned_msg") == mid else mid
        self.save_data()
        self.refresh()

    def _delete_message(self, cid, mid):
        c = self.chats.get(cid)
        if not c:
            return

        def done(ok):
            if not ok:
                return
            c["messages"] = [m for m in c["messages"] if m["id"] != mid]
            if c.get("pinned_msg") == mid:
                c["pinned_msg"] = None
            if mid in (self.reply_to_id, self.editing_id):
                was_edit = self.editing_id == mid
                self.reply_to_id = self.editing_id = None
                self.save_data()
                self.refresh(set_input=was_edit)
                return
            self.save_data()
            self.refresh()

        self.ask_confirm("Удаление", "Удалить сообщение?", done)

    def _save_file_as(self, m):
        f = m.get("file") or {}
        if not os.path.isfile(f.get("path", "")):
            return
        dest, _ = QFileDialog.getSaveFileName(self, "Сохранить как", f.get("name", "file"))
        if dest:
            try:
                shutil.copy2(f["path"], dest)
            except OSError:
                pass

    def _forward_message(self, mid):
        src = self.chats.get(self.current)
        if src and src.get("kind") == "secret":
            self.show_info("Секретный чат", "Пересылка из секретного чата запрещена.")
            return
        m = self._find_msg(self.current, mid)
        if not m:
            return
        targets = sorted(
            [(cid, c) for cid, c in self.chats.items() if c.get("kind") != "secret"],
            key=lambda kv: (kv[1].get("kind") != "saved", kv[1]["name"].lower())
        )
        items = [{"type": "item", "id": cid, "label": c["name"]} for cid, c in targets]
        author = m.get("forwarded_from") or (self.display_name if m["kind"] == "out"
                                             else m.get("sender") or src["name"])

        def handler(d):
            tcid = d.get("id")
            if tcid in self.chats:
                fwd = self._make_msg(tcid, "out", m.get("text", ""), forwarded_from=author,
                                     file=dict(m["file"]) if m.get("file") else None)
                self._push_out(tcid, fwd)
                self.save_data()
                self.open_chat(tcid)
                self.refresh(scroll="bottom")

        self.show_context_menu(items, 300, 200, handler)

    def _retry(self, cid, mid):
        m = self._find_msg(cid, mid)
        if not m:
            return
        m["status"] = "sending"
        m.pop("via", None)
        self._deliver(cid, m)
        self.refresh()

    def _receive(self, cid, text, sender="", file=None, quote="", quote_author="", forwarded_from="",
                 do_refresh=True, via=""):
        c = self.chats[cid]
        msg = self._make_msg(cid, "in", text, sender=sender, file=file, forwarded_from=forwarded_from)
        msg["quote"], msg["quote_author"] = quote, quote_author
        if via:
            msg["via"] = via
        c["messages"].append(msg)
        now = datetime.datetime.now().timestamp()
        c["last_ts"] = c["last_seen"] = now
        if cid == self.current:
            c["last_read_id"] = msg["id"]
        else:
            c["unread"] = c.get("unread", 0) + 1
        if cid != self.current or not self.win.isActiveWindow():
            self._notify(cid, (sender + ": " if sender else "") + self._preview_text(msg))
        self._dirty = True
        if do_refresh:
            self.save_data()
            self.refresh()

    def _notify(self, cid, text):
        c = self.chats.get(cid)
        if not c or c.get("muted") or not self.notify_on:
            return
        QApplication.alert(self.win)
        if self.tray and self.tray_notify:
            self._notified_cid = cid
            body = "Новое сообщение" if c.get("kind") == "secret" else (text[:200] if self.notify_preview else "Новое сообщение")
            self.tray.showMessage(c["name"], body, self.app_icon, 4000)
        if self.notify_sound:
            QApplication.beep()

    def _show_window(self):
        self.win.showNormal()
        self.win.raise_()
        self.win.activateWindow()

    def _open_notified(self):
        self._show_window()
        if self._notified_cid in self.chats:
            self.open_chat(self._notified_cid)

    def _server_url(self, path):
        a = (self.server_addr or DEFAULT_SERVER).strip().rstrip("/")
        if "://" not in a:
            a = "http://" + a
        parts = urllib.parse.urlsplit(a)
        if parts.port is None:
            a = f"{parts.scheme}://{parts.hostname or 'localhost'}:8765"
        return a + path

    def _payload(self, c, msg, max_file, control_ttl=None):
        is_secret = c.get("kind") == "secret"
        text = msg.get("text", "")
        base = {
            "from": self.network_id,
            "from_display": self.display_name,
            "from_bio": self.user_bio if self.priv_profile != "nobody" else "",
            "mid": msg["gid"],
            "quote": msg.get("quote", ""),
            "quote_author": msg.get("quote_author", ""),
            "forwarded_from": msg.get("forwarded_from", ""),
            "ts": msg.get("time", ""),
        }
        if is_secret:
            self._init_secret_keys(c)
            base["secret"] = True
            base["dh_pub"] = c["dh_pub"]
            base["ttl"] = int(c.get("ttl") or 0)
            if control_ttl is not None:
                base["control_ttl"] = control_ttl
            base["text"] = ""
            sk = self._secret_key_bytes(c)
            base["e2e_text"] = e2e_encrypt(sk, text) if text else ""
        else:
            base["text"] = text
        f = msg.get("file")
        if f and os.path.isfile(f.get("path", "")) and os.path.getsize(f["path"]) <= max_file:
            with open(f["path"], "rb") as fh:
                raw_b64 = base64.b64encode(fh.read()).decode("ascii")
            if is_secret:
                base["e2e_file"] = e2e_encrypt(self._secret_key_bytes(c), raw_b64)
            else:
                base["file_data"] = raw_b64
            base["file_name"] = f["name"]
        return base

    def _deliver(self, cid, msg, control_ttl=None):
        c = self.chats.get(cid)
        if not c or c.get("kind") not in ("chat", "secret"):
            return
        target = c["name"]
        mid = msg["id"]
        pkt = dict(self._payload(c, msg, MAX_NET_FILE, control_ttl=control_ttl), to=target)

        def finish_send(ok, via=""):
            m = self._find_msg(cid, mid)
            if m and m.get("status") == "sending":
                m["status"] = "sent" if ok else "error"
                if ok and via:
                    m["via"] = via
            self.save_data()
            self.refresh()

        ep = self.lan.get_peer_endpoint(target) if self.lan else None
        if not ep and c.get("lan_ip"):
            ep = {"ip": c["lan_ip"], "port": int(c.get("lan_port") or LAN_TCP_PORT)}

        def try_http_fallback():
            req = QNetworkRequest(QUrl(self._server_url("/send")))
            req.setHeader(QNetworkRequest.ContentTypeHeader, "application/json")
            req.setRawHeader(b"Authorization", f"Bearer {self.token}".encode("ascii"))
            if hasattr(req, "setTransferTimeout"):
                req.setTransferTimeout(6000)
            reply = self.nam.post(req, QByteArray(json.dumps(pkt, ensure_ascii=False).encode("utf-8")))

            def on_http_done():
                ok = reply.error() == QNetworkReply.NoError
                reply.deleteLater()
                finish_send(ok, "http" if ok else "")

            reply.finished.connect(on_http_done)

        if ep and self.lan:
            def on_lan_done(ok):
                if ok:
                    QTimer.singleShot(0, lambda: finish_send(True, "lan"))
                else:
                    QTimer.singleShot(0, try_http_fallback)

            self.lan.send_packet(target, pkt, on_lan_done, explicit_ip=ep["ip"], explicit_port=ep["port"])
        else:
            try_http_fallback()

    def poll_network(self):
        if self._poll_reply is not None or not self.username or not self.account_authenticated:
            return
        if not self.token:
            if time.time() >= self._auth_retry_at:
                self._server_login()
            return
        url = QUrl(self._server_url("/updates?to=" + urllib.parse.quote(self.username)))
        req = QNetworkRequest(url)
        req.setRawHeader(b"Authorization", f"Bearer {self.token}".encode("ascii"))
        if hasattr(req, "setTransferTimeout"):
            req.setTransferTimeout(5000)
        self._poll_reply = self.nam.get(req)
        self._poll_reply.finished.connect(self._on_poll)

    def _on_poll(self):
        reply, self._poll_reply = self._poll_reply, None
        if reply is None:
            return
        try:
            if reply.attribute(QNetworkRequest.HttpStatusCodeAttribute) == 401 and self.token:
                self.token = self._session_pwd = ""
                self.account_authenticated = False
                self.save_data()
                self._sync_auth_screen()
                return
            if reply.error() != QNetworkReply.NoError:
                return
            try:
                data = json.loads(bytes(reply.readAll()).decode("utf-8") or "{}")
            except (ValueError, UnicodeDecodeError):
                return
        finally:
            reply.deleteLater()
        got = False
        for sig in (data.get("call_signals", []) if isinstance(data, dict) else []):
            if isinstance(sig, dict):
                self._handle_call_signal(sig)
        for ch in (data.get("call_audio", []) if isinstance(data, dict) else []):
            if isinstance(ch, dict):
                self._on_call_audio_chunk(ch.get("from", ""), ch.get("pcm", ""))
        for m in (data.get("messages", []) if isinstance(data, dict) else []):
            got = self._on_net_message(m, via="http") or got
        if got:
            self.save_data()
            self.refresh()

    def _on_net_message(self, m, via=""):
        if not isinstance(m, dict):
            return False
        gid = str(m.get("mid") or "")
        if gid:
            if gid in self._seen_set:
                return False
            self._seen_set.add(gid)
            self.seen.append(gid)
            if len(self.seen) > 3000:
                self._seen_set.discard(self.seen.pop(0))
        sender = str(m.get("from") or "?").strip().lstrip("@")
        if sender in self.blocked_users:
            return False
        self.check_verification_async(sender)
        is_secret = bool(m.get("secret"))
        if is_secret:
            if sender == self.username:
                return False
            cid = self.find_by_name(sender, "secret")
            if not cid:
                cid = self.create_chat(sender, kind="secret")
            c = self.chats[cid]
            if m.get("dh_pub"):
                self._complete_secret_dh(c, str(m["dh_pub"]))
            if "control_ttl" in m:
                sec = int(m.get("control_ttl") or 0)
                c["ttl"] = sec
                self._add_sys_msg(cid, "Таймер выключен." if sec == 0 else f"Таймер самоуничтожения: {fmt_ttl(sec)}")
            return True
        else:
            if sender == self.username:
                return False
            cid = self.find_by_name(sender, "chat") or self.create_chat(sender)
            c = self.chats[cid]
            if m.get("from_bio"):
                c["peer_bio"] = str(m["from_bio"])
                c["peer_username"] = sender
            text = str(m.get("text") or "")
            if is_secret and m.get("e2e_text"):
                try:
                    text = e2e_decrypt(self._secret_key_bytes(c), str(m["e2e_text"]))
                except Exception as e:  # noqa: BLE001
                    text = f"[Ошибка расшифровки E2E: {e}]"
            file = None
            if m.get("file_name") and (m.get("file_data") or m.get("e2e_file")):
                name = os.path.basename(str(m["file_name"])) or "file"
                dest = os.path.join(MEDIA_DIR, f"{uuid.uuid4().hex[:8]}_{name}")
                try:
                    b64_payload = str(m.get("file_data") or "")
                    if is_secret and m.get("e2e_file"):
                        b64_payload = e2e_decrypt(self._secret_key_bytes(c), str(m["e2e_file"]))
                    with open(dest, "wb") as fh:
                        fh.write(base64.b64decode(b64_payload))
                    file = {"name": name, "path": dest, "size": os.path.getsize(dest),
                            "mime": mimetypes.guess_type(name)[0] or "application/octet-stream"}
                except Exception:  # noqa: BLE001
                    pass
            if not text and not file:
                return False
            self._receive(cid, text, sender="", file=file,
                          quote=str(m.get("quote") or ""), quote_author=str(m.get("quote_author") or ""),
                          forwarded_from=str(m.get("forwarded_from") or ""), do_refresh=False, via=via)
            return True

    def _ble_addr_for(self, name):
        if not self.ble_mode or not self.ble:
            return None
        h = name_hash(name).hex()
        now = time.time()
        best = None
        for addr, p in self.ble_peers.items():
            if p.get("hash") == h and now - p.get("seen", 0) < BLE_PEER_TTL:
                if best is None or p.get("rssi", -999) > self.ble_peers[best].get("rssi", -999):
                    best = addr
        return best

    def _ble_start(self):
        if self.ble:
            return True
        if not BLE_AVAILABLE:
            self.ble_mode = False
            self.refresh()
            return False
        self.ble = BleTransport(self.username or "user", self)
        self.ble.received.connect(self._on_ble_received)
        self.ble.peers_changed.connect(self._on_ble_peers)
        self.ble.send_done.connect(self._on_ble_sent)
        self.ble.state_changed.connect(lambda *_: None)
        self.ble.start()
        return True

    def _ble_stop(self):
        b, self.ble = self.ble, None
        if b:
            b.stop()
        self.ble_peers = {}
        self._ble_present = frozenset()
        for cb in list(self._ble_cbs.values()):
            cb(False)
        self._ble_cbs.clear()

    def act_toggle_ble(self, d):
        if self.ble_mode:
            self.ble_mode = False
            self._ble_stop()
            self.save_data()
            self.refresh()
            return
        self.ble_mode = True
        if self._ble_start():
            self.save_data()
            self.refresh()

    def _ble_send(self, addr, data, cb):
        raw = zlib.compress(json.dumps(data, ensure_ascii=False).encode("utf-8"))
        tok = uuid.uuid4().hex
        self._ble_cbs[tok] = cb
        self.ble.send(addr, raw, tok)

    def _on_ble_sent(self, tok, ok):
        cb = self._ble_cbs.pop(tok, None)
        if cb:
            cb(ok)

    def _on_ble_received(self, text):
        try:
            m = json.loads(text)
        except ValueError:
            return
        if self._on_net_message(m, via="ble"):
            self.save_data()
            self.refresh()

    def _on_ble_peers(self, snap_json):
        try:
            lst = json.loads(snap_json)
        except ValueError:
            return
        now = time.time()
        self.ble_peers = {p["addr"]: p for p in lst if now - p.get("seen", 0) < BLE_PEER_TTL}
        present = frozenset(p.get("hash", "") for p in self.ble_peers.values() if p.get("hash"))
        if present != self._ble_present:
            self._ble_present = present
            self.refresh()

    def act_ble_nearby(self, d):
        if not self.ble_mode:
            self.show_info("Bluetooth", "Включите Bluetooth в меню.")
            return
        now = time.time()
        peers = [p for p in self.ble_peers.values() if now - p.get("seen", 0) < BLE_PEER_TTL]
        if not peers:
            self.show_info("Рядом (Bluetooth)", "Устройств поблизости не найдено.")
            return
        items = []
        for idx, p in enumerate(peers):
            label = p.get("short") or p.get("hash", "")[:8]
            items.append({"type": "item", "id": f"ble_{idx}", "label": f"{label} ({p.get('rssi', '?')} dBm)"})

        def chosen(dd):
            ident = dd.get("id", "")
            if ident.startswith("ble_"):
                i = int(ident.split("_")[1])
                if 0 <= i < len(peers):
                    p = peers[i]
                    name = p.get("short") or p.get("hash", "")[:8]
                    cid = self.find_by_name(name, "chat") or self.create_chat(name)
                    self.open_chat(cid)

        self.show_context_menu(items, d.get("x", 120), d.get("y", 120), chosen)

    def closeEvent(self, event):
        self.call_mgr.stop_audio_stream()
        if self.lan:
            self.lan.stop()
        self._ble_stop()
        self.save_data()
        event.accept()


class MainWindow(QMainWindow):
    def __init__(self):
        super().__init__()
        self.resize(1060, 720)
        self.view = Messenger(self)
        self.setCentralWidget(self.view)
        self.setWindowIcon(self.view.app_icon)

    def closeEvent(self, event):
        self.view.closeEvent(event)
        super().closeEvent(event)


def main():
    app = QApplication(sys.argv)
    app.setQuitOnLastWindowClosed(True)
    win = MainWindow()
    win.show()
    sys.exit(app.exec_())


if __name__ == "__main__":
    main()
