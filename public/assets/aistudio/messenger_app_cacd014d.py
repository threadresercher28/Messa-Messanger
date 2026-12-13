#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Мессенджер в стиле Telegram. Весь UI на HTML/CSS.
Переписка: через сервер (сетевой режим) и/или напрямую по Bluetooth LE — без интернета.
Поддерживает: группы с правами, секретные чаты (E2E + таймер самоуничтожения),
настройки конфиденциальности и HTML-профили."""

import asyncio
import base64
import datetime
import hashlib
import hmac
import html
import json
import mimetypes
import os
import re
import secrets
import shutil
import struct
import sys
import threading
import time
import urllib.parse
import uuid
import zlib

from PyQt5.QtCore import QByteArray, QFile, QIODevice, QObject, Qt, QTimer, QUrl, pyqtSignal, pyqtSlot
from PyQt5.QtGui import QColor, QDesktopServices, QFont, QIcon, QPainter, QPixmap
from PyQt5.QtNetwork import QNetworkAccessManager, QNetworkReply, QNetworkRequest
from PyQt5.QtWebChannel import QWebChannel
from PyQt5.QtWebEngineWidgets import QWebEnginePage, QWebEngineSettings, QWebEngineView
from PyQt5.QtWidgets import QApplication, QFileDialog, QMainWindow, QSystemTrayIcon

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
DATA_FILE = os.path.join(BASE_DIR, "messenger_data.json")
MEDIA_DIR = os.path.join(BASE_DIR, "messenger_media")
DEFAULT_SERVER = "localhost:8765"
MAX_NET_FILE = 5 * 1024 * 1024
SAVED_ID = "saved"

AV_COLORS = ["av0", "av1", "av2", "av3", "av4", "av5", "av6"]
REACTIONS = ["👍", "❤️", "😂", "😮", "😢", "🔥", "🎉", "👎"]
EMOJIS = ["😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "😉", "😊", "😇", "🥰", "😍",
          "🤩", "😘", "😋", "😎", "🤔", "🤗", "🤫", "🤭", "😏", "😴", "😢", "😭", "😤", "😡",
          "🥳", "😱", "👍", "👎", "👏", "🙏", "💪", "🤝", "👌", "✌️", "🎉", "🔥", "❤️", "💔",
          "⭐", "✅", "❌", "⚡", "☀️", "🌙", "🍕", "☕", "🎵", "📷", "💻", "🎁", "🚀", "💯"]
MONTHS = ["января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа",
          "сентября", "октября", "ноября", "декабря"]
WEEKDAYS = ["пн", "вт", "ср", "чт", "пт", "сб", "вс"]

# Параметры группы Диффи-Хеллмана RFC 3526 (2048-bit MODP) для E2E в секретных чатах без внешних библиотек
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
    "MENU": '<svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M3 6h18v2H3zm0 5h18v2H3zm0 5h18v2H3z"/></svg>',
    "SEARCH": '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="11" cy="11" r="7"/><path d="M21 21l-5-5"/></svg>',
    "BACK": '<svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M15 4l-8 8 8 8 1.4-1.4L9.8 12l6.6-6.6z"/></svg>',
    "DOTS": '<svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><circle cx="12" cy="5" r="2"/><circle cx="12" cy="12" r="2"/><circle cx="12" cy="19" r="2"/></svg>',
    "UP": '<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M12 8l-6 6 1.4 1.4 4.6-4.6 4.6 4.6L18 14z"/></svg>',
    "DOWN": '<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M12 16l6-6-1.4-1.4-4.6 4.6-4.6-4.6L6 10z"/></svg>',
    "CLIP": '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M21 11.5l-8.6 8.6a5 5 0 01-7.1-7.1l8.6-8.6a3.3 3.3 0 014.7 4.7l-8.6 8.6a1.7 1.7 0 01-2.4-2.4l8-8"/></svg>',
    "SMILE": '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="9"/><path d="M8 14s1.5 2 4 2 4-2 4-2" stroke-linecap="round"/><circle cx="9" cy="9.5" r="1" fill="currentColor"/><circle cx="15" cy="9.5" r="1" fill="currentColor"/></svg>',
    "SEND": '<svg width="24" height="24" viewBox="0 0 24 24" fill="currentColor"><path d="M3 20.5V14l9-2-9-2V3.5L22 12z"/></svg>',
    "REPLY": '<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M10 9V5l-7 7 7 7v-4.1c5 0 8.5 1.6 11 5.1-1-5-4-10-11-11z"/></svg>',
    "EDIT": '<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M3 17.2V21h3.8L17.8 9.9l-3.8-3.8zM20.7 7a1 1 0 000-1.4l-2.3-2.3a1 1 0 00-1.4 0l-1.8 1.8 3.8 3.8z"/></svg>',
    "FILE": '<svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor"><path d="M14 2H6a2 2 0 00-2 2v16a2 2 0 002 2h12a2 2 0 002-2V8zm-1 7V3.5L18.5 9z"/></svg>',
    "BOOKMARK": '<svg width="26" height="26" viewBox="0 0 24 24" fill="#fff"><path d="M17 3H7a2 2 0 00-2 2v16l7-3 7 3V5a2 2 0 00-2-2z"/></svg>',
    "PIN": '<svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><path d="M16 9V4h1V2H7v2h1v5l-2 2v2h5.2v7h1.6v-7H18v-2z"/></svg>',
    "MUTE": '<svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><path d="M16.5 12A4.5 4.5 0 0014 8v2.2l2.4 2.4c.1-.2.1-.4.1-.6zM19 12c0 .9-.2 1.8-.5 2.6l1.5 1.5A8.8 8.8 0 0021 12a9 9 0 00-7-8.8v2.1c2.9.9 5 3.5 5 6.7zM4.3 3L3 4.3 7.7 9H3v6h4l5 5v-6.7l4.3 4.3c-.7.5-1.4.9-2.3 1.2v2a9 9 0 003.7-1.8l2 2 1.3-1.3-9-9zM12 4L9.9 6.1 12 8.2z"/></svg>',
    "LOCK": '<svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><path d="M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z"/></svg>',
    "TIMER": '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 1.5M9 2h6" stroke-linecap="round"/></svg>',
}
TICK_SENDING = '<svg class="tick" width="14" height="14" viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.4"><circle cx="7" cy="7" r="5.5"/><path d="M7 4v3.2l2 1.2"/></svg>'
TICK_ONE = '<svg class="tick" width="16" height="12" viewBox="0 0 16 12" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M2 6.5l3 3L11 2.5"/></svg>'
TICK_TWO = '<svg class="tick" width="18" height="12" viewBox="0 0 18 12" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M1.5 6.5l3 3L10.5 2.5"/><path d="M8 9.5L15.5 2.5"/></svg>'
TICK_ERR = '<svg class="tick err" width="14" height="14" viewBox="0 0 14 14"><circle cx="7" cy="7" r="6" fill="currentColor"/><path d="M7 3.5v4.2M7 9.6v.6" stroke="#fff" stroke-width="1.6" stroke-linecap="round"/></svg>'


# ================= Криптография для секретных чатов =================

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
    """Аутентифицированное шифрование (HMAC-SHA256 CTR + MAC) на стандартной библиотеке."""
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


PAGE = r"""<!DOCTYPE html>
<html lang="ru"><head><meta charset="UTF-8"><title>Мессенджер</title>
<style>
:root{--bg:#0e1621;--panel:#17212b;--panel2:#1e2c3a;--hover:#202b36;--active:#2b5278;--text:#f5f5f5;
--dim:#7f91a4;--accent:#5288c1;--link:#6ab3f3;--out:#2b5278;--in:#182533;--field:#242f3d;--line:#0b1118;
--meta-in:#6d7f8f;--meta-out:#7da8d3;--tick:#6ab3f3;--danger:#ec3942;--secret:#4fae4e;--shadow:0 6px 24px rgba(0,0,0,.45);
--wall:radial-gradient(circle at 25% 20%,#172534 0,#0e1621 65%);--sel:rgba(106,179,243,.28);
--radius:15px;--msize:14px}
body.light{--bg:#fff;--panel:#fff;--panel2:#fff;--hover:#f4f4f5;--active:#3390ec;--text:#000;--dim:#707579;
--accent:#3390ec;--link:#3390ec;--out:#effdde;--in:#fff;--field:#f1f1f1;--line:#dadce0;--meta-in:#a1aab3;
--meta-out:#4fae4e;--tick:#4fae4e;--shadow:0 6px 24px rgba(0,0,0,.16);
--wall:linear-gradient(160deg,#d9e6b8 0%,#b9d29a 50%,#9cc489 100%);--sel:rgba(51,144,236,.22)}
*{margin:0;padding:0;box-sizing:border-box}
::-webkit-scrollbar{width:6px;height:6px}::-webkit-scrollbar-thumb{background:rgba(128,140,155,.45);border-radius:3px}
html,body{height:100%}
body{font-family:"Segoe UI",Roboto,"Helvetica Neue",Arial,sans-serif;background:var(--bg);color:var(--text);overflow:hidden;font-size:var(--msize)}
svg{display:block}
.app{display:flex;height:100%}
.sidebar{width:340px;min-width:260px;background:var(--panel);display:flex;flex-direction:column;border-right:1px solid var(--line)}
.side-head{display:flex;align-items:center;gap:8px;padding:8px 10px;position:relative}
.ibtn{width:40px;height:40px;border:none;border-radius:50%;background:transparent;color:var(--dim);cursor:pointer;display:flex;align-items:center;justify-content:center;flex-shrink:0;position:relative}
.ibtn:hover{background:var(--hover);color:var(--text)}
.ibtn:focus-visible{outline:2px solid var(--accent)}
.send{color:var(--accent)}.send:hover{color:var(--accent)}
.search-wrap{flex:1;display:flex;align-items:center;gap:8px;background:var(--field);border-radius:20px;padding:0 12px;height:38px;color:var(--dim);border:2px solid transparent}
.search-wrap:focus-within{border-color:var(--accent);background:var(--panel)}
.search-wrap input{flex:1;background:transparent;border:none;color:var(--text);font-size:14px;outline:none;min-width:0}
.clear{border:none;background:transparent;color:var(--dim);cursor:pointer;font-size:14px;display:none}
.search-wrap.has .clear{display:block}
.menu{display:none;position:absolute;top:52px;left:8px;background:var(--panel2);border-radius:10px;box-shadow:var(--shadow);padding:0 0 6px;min-width:270px;z-index:50;overflow:hidden;max-height:calc(100vh - 64px);overflow-y:auto}
.menu.open{display:block}
.menu div[data-act]{display:flex;align-items:center;gap:14px;padding:9px 18px;cursor:pointer}
.menu div[data-act]:hover{background:var(--hover)}
.mi{width:20px;text-align:center;color:var(--dim);flex-shrink:0}
.me{padding:14px 18px 12px;border-bottom:1px solid var(--line);margin-bottom:6px;cursor:pointer;display:flex;align-items:center;gap:12px}
.me:hover{background:var(--hover)}
.me-info{min-width:0;flex:1}
.me-name{font-weight:600;font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.me-sub{display:block;font-weight:400;color:var(--dim);font-size:12px;margin-top:2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.chat-list{flex:1;overflow-y:auto;padding:0 6px 6px}
.chat-item{display:flex;gap:10px;padding:7px 9px;cursor:pointer;border-radius:10px;align-items:center}
.chat-item:hover{background:var(--hover)}
.chat-item.active{background:var(--active);color:#fff}
.chat-item.active .chat-time,.chat-item.active .chat-preview,.chat-item.active .pv-name,.chat-item.active .tick,.chat-item.active .pin-ic,.chat-item.active .sec-ic{color:rgba(255,255,255,.85)!important}
.chat-item.active .badge{background:#fff;color:var(--active)}
.avatar{width:54px;height:54px;border-radius:50%;flex-shrink:0;display:flex;align-items:center;justify-content:center;font-weight:600;font-size:20px;color:#fff;user-select:none}
.avatar.sm{width:42px;height:42px;font-size:16px}
.avatar.lg{width:76px;height:76px;font-size:28px}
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
.chat-name span{overflow:hidden;text-overflow:ellipsis}
.sec-ic{color:var(--secret);flex-shrink:0;display:inline-flex}
.chat-time{font-size:12px;color:var(--dim);flex-shrink:0;display:flex;align-items:center;gap:3px}
.chat-preview{color:var(--dim);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;flex:1;min-width:0}
.pv-name{color:var(--text)}.pv-draft{color:var(--danger)}
.badge{background:var(--accent);color:#fff;font-size:12px;font-weight:600;min-width:22px;height:22px;border-radius:11px;display:flex;align-items:center;justify-content:center;padding:0 7px;flex-shrink:0}
.badge.muted{background:#8a96a3}
.pin-ic,.mute-ic{color:var(--dim);flex-shrink:0}
.empty-list{padding:40px 16px;color:var(--dim);text-align:center;line-height:1.6}
.main{flex:1;display:flex;flex-direction:column;position:relative;background:var(--wall);min-width:0}
#chat-area{flex:1;display:flex;flex-direction:column;position:relative;min-height:0}
.top{display:flex;align-items:center;background:var(--panel);border-bottom:1px solid var(--line);padding:0 8px;height:56px;flex-shrink:0}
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
.message{position:relative;max-width:min(480px,80%);min-width:60px;padding:6px 10px 7px;border-radius:var(--radius);line-height:1.35;overflow-wrap:anywhere;box-shadow:0 1px 1px rgba(0,0,0,.15)}
.message.in{background:var(--in)}.message.out{background:var(--out)}
.message.in.tail{border-bottom-left-radius:4px}.message.out.tail{border-bottom-right-radius:4px}
.message.flash{animation:fl 1.6s}
@keyframes fl{0%,60%{box-shadow:0 0 0 999px var(--sel) inset}100%{box-shadow:0 1px 1px rgba(0,0,0,.15)}}
.text{white-space:pre-wrap}
.text a{color:var(--link)}
.out .text a{color:inherit;text-decoration:underline}
.text code{font-family:Consolas,"Courier New",monospace;font-size:.92em;background:rgba(127,127,127,.18);padding:1px 4px;border-radius:4px}
.text pre{font-family:Consolas,"Courier New",monospace;font-size:.9em;background:rgba(127,127,127,.15);padding:6px 8px;border-radius:6px;margin:3px 0;white-space:pre-wrap;border-left:3px solid var(--link)}
.spoiler{background:var(--dim);color:transparent;border-radius:3px;cursor:pointer}
.spoiler a{color:transparent}
.spoiler.shown{background:transparent;color:inherit;cursor:text}
.meta{position:absolute;right:9px;bottom:5px;font-size:12px;display:flex;align-items:center;gap:3px;user-select:none;white-space:nowrap}
.in .meta{color:var(--meta-in)}.out .meta{color:var(--meta-out)}
.tick{color:var(--tick)}.tick.err{color:var(--danger)}
.ttl-badge{color:var(--secret);font-weight:600;font-size:11px;display:inline-flex;align-items:center;gap:2px}
.spacer{display:inline-block;width:42px;height:10px}
.spacer.s-out{width:62px}.spacer.s-ed{margin-left:68px}.spacer.s-ble{margin-right:16px}.spacer.s-ttl{margin-right:34px}
.meta .via{opacity:.8;font-size:11px}
.sender{font-weight:600;font-size:13px;margin-bottom:2px}
.sc0{color:#fc5c51}.sc1{color:#fa790f}.sc2{color:#895dd5}.sc3{color:#0fb297}.sc4{color:#00a0b5}.sc5{color:#3ca5ec}.sc6{color:#d54fa2}
.fwd{font-size:13px;color:var(--link);margin-bottom:3px}
.out .fwd{color:var(--meta-out)}
.reply-quote{display:flex;flex-direction:column;border-left:3px solid var(--link);background:rgba(127,160,200,.13);padding:3px 8px;border-radius:4px;margin:2px 0 5px;cursor:pointer;font-size:13px;min-width:0}
.reply-quote b{color:var(--link);font-weight:600}
.out .reply-quote{border-color:var(--meta-out)}.out .reply-quote b{color:var(--meta-out)}
.reply-quote span{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.photo{display:block;max-width:100%;max-height:360px;border-radius:10px;margin-bottom:4px;cursor:pointer;min-width:120px}
.file{display:flex;align-items:center;gap:10px;cursor:pointer;padding:2px 0 4px;min-width:200px}
.file-ic{width:44px;height:44px;border-radius:50%;background:var(--accent);color:#fff;display:flex;align-items:center;justify-content:center;flex-shrink:0}
.file-name{font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:260px}
.file-size{font-size:12px;color:var(--meta-in)}.out .file-size{color:var(--meta-out)}
.reacts{display:flex;flex-wrap:wrap;gap:4px;margin:4px 0 2px}
.react{background:rgba(127,160,200,.22);border-radius:12px;padding:2px 8px;font-size:13px;cursor:pointer;user-select:none}
.react.mine{background:var(--accent);color:#fff}
.message.jumbo{background:transparent;box-shadow:none;font-size:46px;line-height:1.15;padding:0 4px 20px}
.message.jumbo .meta{background:rgba(0,0,0,.32);color:#fff;border-radius:10px;padding:1px 6px;bottom:0}
.message.jumbo .meta .tick{color:#fff}
.message.jumbo .spacer{display:none}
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

.modal-overlay{display:none;position:fixed;inset:0;background:rgba(0,0,0,.55);z-index:100;align-items:center;justify-content:center;backdrop-filter:blur(2px)}
.modal-overlay.show{display:flex}
.modal-box{background:var(--panel);border-radius:14px;padding:20px 24px;min-width:340px;max-width:540px;max-height:86vh;overflow-y:auto;box-shadow:var(--shadow);color:var(--text)}
.modal-title{font-size:17px;font-weight:600;margin-bottom:12px;display:flex;align-items:center;justify-content:space-between;gap:8px}
.modal-body{color:var(--text);white-space:pre-wrap;margin-bottom:16px;line-height:1.5;font-size:14px}
.modal-input-row{margin-bottom:16px}
.modal-input-row textarea{width:100%;background:var(--field);border:1px solid var(--line);color:var(--text);border-radius:8px;padding:9px 12px;font-family:inherit;font-size:14px;resize:vertical;min-height:40px;max-height:200px;outline:none}
.modal-input-row textarea:focus{border-color:var(--accent)}
.modal-actions{display:flex;gap:8px;justify-content:flex-end;flex-wrap:wrap;margin-top:12px}
.modal-actions button,.settings-content button,.profile-card button,.grp-card button{padding:8px 16px;border:none;border-radius:8px;cursor:pointer;font-size:14px;font-family:inherit}
.modal-actions .btn-primary,.settings-content .btn-primary,.profile-card .btn-primary,.grp-card .btn-primary{background:var(--accent);color:#fff}
.modal-actions .btn-primary:hover,.settings-content .btn-primary:hover,.profile-card .btn-primary:hover,.grp-card .btn-primary:hover{filter:brightness(1.1)}
.modal-actions .btn-secondary,.settings-content .btn-secondary,.profile-card .btn-secondary,.grp-card .btn-secondary{background:var(--field);color:var(--text);border:1px solid var(--line)}
.modal-actions .btn-secondary:hover,.grp-card .btn-secondary:hover{background:var(--hover)}
.modal-actions .btn-danger,.settings-content .btn-danger,.profile-card .btn-danger,.grp-card .btn-danger{background:var(--danger);color:#fff}

.ctx-menu{display:none;position:fixed;background:var(--panel2);border-radius:10px;box-shadow:var(--shadow);padding:6px 0;min-width:220px;max-width:290px;z-index:200;color:var(--text)}
.ctx-menu.show{display:block}
.ctx-menu .ctx-item{padding:8px 16px;cursor:pointer;font-size:14px;display:flex;align-items:center;gap:10px}
.ctx-menu .ctx-item:hover{background:var(--hover)}
.ctx-menu .ctx-sep{height:1px;background:var(--line);margin:4px 0}
.ctx-menu .ctx-reactions{display:flex;gap:2px;padding:6px 10px;flex-wrap:wrap}
.ctx-menu .ctx-reactions button{background:transparent;border:none;font-size:20px;cursor:pointer;padding:4px 6px;border-radius:6px}
.ctx-menu .ctx-reactions button:hover{background:var(--hover);transform:scale(1.15)}

.settings-box{min-width:580px;max-width:740px;max-height:84vh;display:flex;flex-direction:column;padding:16px 0 16px 24px;overflow:hidden}
.settings-box .modal-title{padding-right:24px}
.settings-tabs{display:flex;gap:4px;border-bottom:1px solid var(--line);margin-bottom:12px;overflow-x:auto;padding:0 24px 8px 0}
.settings-tabs::-webkit-scrollbar{height:3px}
.stab-btn{background:transparent;border:none;color:var(--dim);padding:8px 12px;cursor:pointer;border-radius:8px;font-size:13px;white-space:nowrap;font-family:inherit}
.stab-btn:hover{background:var(--hover);color:var(--text)}
.stab-btn.active{background:var(--accent);color:#fff}
.settings-content{flex:1;overflow-y:auto;padding:4px 24px 4px 0;min-height:240px}
.settings-content .stab{display:flex;flex-direction:column;gap:12px}
.settings-content label,.grp-card label{display:flex;flex-direction:column;gap:4px;color:var(--dim);font-size:13px}
.settings-content label>input[type="text"],.settings-content label>input[type="password"],.settings-content label>input[type="number"],
.settings-content label>select,.settings-content label>textarea,
.grp-card input[type="text"],.grp-card textarea,.grp-card select{
    background:var(--field);border:1px solid var(--line);color:var(--text);padding:8px 10px;border-radius:8px;
    font-size:14px;font-family:inherit;outline:none;width:100%}
.settings-content input:focus,.settings-content select:focus,.settings-content textarea:focus,
.grp-card input:focus,.grp-card textarea:focus{border-color:var(--accent)}
.settings-content .chk,.grp-card .chk{flex-direction:row;align-items:center;gap:8px;color:var(--text);font-size:14px;cursor:pointer;padding:4px 0}
.settings-content .chk input,.grp-card .chk input{margin:0;width:16px;height:16px;flex-shrink:0}
.settings-content .hint,.grp-card .hint{color:var(--dim);font-size:13px;line-height:1.5}
.settings-content .hint b{color:var(--text);font-weight:500}
.row-2{display:grid;grid-template-columns:1fr 1fr;gap:10px}

/* HTML Профиль и Управление группой */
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

.contacts-list{max-height:50vh;overflow-y:auto;margin-bottom:12px;display:flex;flex-direction:column;gap:4px;min-width:360px}
.contact-item{display:flex;align-items:center;gap:8px;padding:8px 10px;border-radius:8px}
.contact-item:hover{background:var(--hover)}
.contact-item .contact-name{flex:1;font-size:14px}
.contact-item button{background:var(--field);color:var(--text);border:1px solid var(--line);padding:5px 12px;border-radius:6px;cursor:pointer;font-size:13px}
.contact-item button:hover{background:var(--accent);color:#fff;border-color:var(--accent)}

/* Экран блокировки по код-паролю */
.lock-screen{display:none;position:fixed;inset:0;background:var(--bg);z-index:500;align-items:center;justify-content:center;flex-direction:column;gap:14px}
.lock-screen.show{display:flex}
.lock-box{background:var(--panel);padding:28px 32px;border-radius:16px;box-shadow:var(--shadow);text-align:center;min-width:320px}
.lock-box h2{font-size:18px;margin:10px 0 6px}
.lock-box p{color:var(--dim);font-size:13px;margin-bottom:14px}
.lock-box input{width:100%;background:var(--field);border:1px solid var(--line);color:var(--text);padding:10px 14px;border-radius:10px;font-size:16px;text-align:center;outline:none;margin-bottom:10px}
.lock-box input:focus{border-color:var(--accent)}
.lock-err{color:var(--danger);font-size:13px;min-height:18px;margin-bottom:6px}

body.wall-1{--wall:linear-gradient(135deg,#667eea 0%,#764ba2 100%)}
body.compact .message{padding:4px 8px 5px}
body.compact .row.gap{margin-top:4px}
body.compact .chat-item{padding:5px 8px}
body.compact .avatar{width:46px;height:46px;font-size:17px}
body.compact .avatar.sm{width:38px;height:38px;font-size:15px}

@media (max-width:700px){.sidebar{width:100%;border:none}.main{display:none}body.chat-open .sidebar{display:none}
body.chat-open .main{display:flex}.back{display:flex}.message{max-width:88%}
.settings-box,.modal-box{min-width:auto;width:calc(100vw - 24px)}}
@media (prefers-reduced-motion:reduce){.message.flash{animation:none;outline:2px solid var(--accent)}}
</style></head>
<body class="no-chat">
<div class="lock-screen" id="lock-screen">
  <div class="lock-box">
    <div style="font-size:36px">🔒</div>
    <h2>Мессенджер заблокирован</h2>
    <p>Введите код-пароль конфиденциальности</p>
    <input type="password" id="lock-inp" placeholder="Код-пароль">
    <div class="lock-err" id="lock-err"></div>
    <button class="btn-primary" style="width:100%;padding:10px;border:none;border-radius:10px;background:var(--accent);color:#fff;font-size:15px;cursor:pointer" onclick="submitUnlock()">Разблокировать</button>
  </div>
</div>

<div class="app">
<aside class="sidebar">
 <div class="side-head">
  <button class="ibtn" id="burger" title="Меню">%%MENU%%</button>
  <div class="menu" id="menu">
   <div class="me" id="me" data-act="my_profile" title="Открыть мой профиль"></div>
   <div data-act="my_profile"><span class="mi">🪪</span>Мой профиль</div>
   <div data-act="newchat"><span class="mi">✎</span>Новый чат</div>
   <div data-act="newsecret"><span class="mi">🔒</span>Новый секретный чат</div>
   <div data-act="newgroup"><span class="mi">👥</span>Создать группу</div>
   <div data-act="contacts"><span class="mi">👤</span>Контакты</div>
   <div data-act="saved"><span class="mi">🔖</span>Избранное</div>
   <div data-act="toggle_net"><span class="mi">⇄</span><span id="net-label">Сеть</span></div>
   <div data-act="toggle_ble"><span class="mi">ᛒ</span><span id="ble-label">Bluetooth</span></div>
   <div data-act="ble_nearby"><span class="mi">📡</span>Рядом (Bluetooth)</div>
   <div data-act="theme"><span class="mi">🌙</span><span id="theme-label">Ночной режим</span></div>
   <div data-act="lock_now" id="menu-lock-btn" style="display:none"><span class="mi">🔐</span>Заблокировать экран</div>
   <div data-act="settings"><span class="mi">⚙</span>Настройки</div>
   <div data-act="about"><span class="mi">?</span>Возможности</div>
  </div>
  <div class="search-wrap" id="swrap">%%SEARCH%%<input id="search" placeholder="Поиск"><button class="clear" id="sclear" title="Очистить">✕</button></div>
 </div>
 <div class="chat-list" id="chat-list"></div>
</aside>
<main class="main">
 <div id="chat-area">
  <div class="top">
   <button class="ibtn back" data-act="back" title="Назад">%%BACK%%</button>
   <div id="hdr" data-act="info"></div>
   <button class="ibtn" id="ttlbtn" data-act="secret_ttl" title="Таймер самоуничтожения" style="display:none">%%TIMER%%<span class="ttl-pill" id="ttlpill"></span></button>
   <button class="ibtn" id="sbtn" title="Поиск (Ctrl+F)">%%SEARCH%%</button>
   <button class="ibtn" data-act="chat_menu" title="Ещё">%%DOTS%%</button>
  </div>
  <div class="bar" id="sbar"><input id="sinp" placeholder="Поиск по сообщениям"><span id="scount"></span>
   <button class="ibtn" id="sup" title="Раньше">%%UP%%</button><button class="ibtn" id="sdown" title="Позже">%%DOWN%%</button>
   <button class="ibtn" id="sclose" title="Закрыть">✕</button></div>
  <div class="bar" id="pbar"><div class="bar-line"></div><div class="bar-body" id="pbody"><div class="bar-title">Закреплённое сообщение</div><div class="bar-text" id="ptext"></div></div>
   <button class="ibtn" data-act="unpin" title="Открепить">✕</button></div>
  <div class="messages" id="msgs"></div>
  <button class="scroll-btn" id="sdbtn" title="Вниз">%%DOWN%%</button>
  <div class="compose">
   <div class="bar" id="rbar"><span class="ibtn send" id="ricon"></span><div class="bar-line"></div>
    <div class="bar-body" id="rbody"><div class="bar-title" id="rtitle"></div><div class="bar-text" id="rtext"></div></div>
    <button class="ibtn" data-act="cancel" title="Отмена (Esc)">✕</button></div>
   <div class="input-row">
    <button class="ibtn" data-act="attach" title="Прикрепить файл">%%CLIP%%</button>
    <textarea id="inp" rows="1" placeholder="Написать сообщение..."></textarea>
    <button class="ibtn" id="ebtn" title="Эмодзи">%%SMILE%%</button>
    <button class="ibtn send" id="send" title="Отправить (Enter)">%%SEND%%</button>
    <div class="emoji-picker" id="emoji">%%EMOJIS%%</div>
   </div>
  </div>
 </div>
 <div id="nochat"><span>Выберите, кому хотели бы написать</span></div>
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

<!-- HTML-модальное окно профиля -->
<div class="modal-overlay" id="profile-modal">
  <div class="modal-box" style="min-width:420px;max-width:500px">
    <div class="modal-title">
      <span id="prof-modal-title">Профиль</span>
      <button class="ibtn" style="width:32px;height:32px" onclick="$('profile-modal').classList.remove('show')">✕</button>
    </div>
    <div id="prof-modal-body"></div>
  </div>
</div>

<!-- HTML-модальное окно управления группой -->
<div class="modal-overlay" id="group-modal">
  <div class="modal-box" style="min-width:480px;max-width:600px">
    <div class="modal-title">
      <span>Управление группой</span>
      <button class="ibtn" style="width:32px;height:32px" onclick="$('group-modal').classList.remove('show')">✕</button>
    </div>
    <div id="group-modal-body"></div>
  </div>
</div>

<div class="modal-overlay" id="settings-modal">
  <div class="modal-box settings-box">
    <div class="modal-title">Настройки</div>
    <div class="settings-tabs">
      <button class="stab-btn active" data-stab="profile">👤 Профиль</button>
      <button class="stab-btn" data-stab="privacy">🔒 Конфиденциальность</button>
      <button class="stab-btn" data-stab="network">🌐 Сеть</button>
      <button class="stab-btn" data-stab="appearance">🎨 Вид</button>
      <button class="stab-btn" data-stab="notifications">🔔 Уведомления</button>
      <button class="stab-btn" data-stab="behavior">⚙ Поведение</button>
      <button class="stab-btn" data-stab="advanced">🔧 Дополнительно</button>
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
        <label>Имя пользователя (@username — уникальный логин для сети и поиска)
          <input type="text" data-key="username" placeholder="ivan_dev">
        </label>
        <label>О себе
          <textarea data-key="user_bio" rows="2" placeholder="Несколько слов о себе..."></textarea>
        </label>
        <p class="hint">Отображаемое имя формируется из Имени и Фамилии. По <b>@username</b> вас находят собеседники в сети и по Bluetooth.</p>
      </div>
      <div class="stab" data-stab="privacy" style="display:none">
        <label>Кто видит время последнего захода и статус «в сети»
          <select data-key="priv_last_seen">
            <option value="all">Все</option>
            <option value="contacts">Мои контакты</option>
            <option value="nobody">Никто</option>
          </select>
        </label>
        <label>Кто может видеть фото и данные профиля
          <select data-key="priv_profile">
            <option value="all">Все</option>
            <option value="contacts">Мои контакты</option>
            <option value="nobody">Никто</option>
          </select>
        </label>
        <label>Кто может добавлять меня в группы
          <select data-key="priv_groups">
            <option value="all">Все</option>
            <option value="contacts">Только контакты</option>
          </select>
        </label>
        <label>Код-пароль для блокировки приложения (оставьте пустым, чтобы отключить)
          <input type="password" data-key="passcode" placeholder="••••">
        </label>
        <label class="chk"><input type="checkbox" data-key="secret_default_self_destruct">Автоматически включать таймер (1 мин) в новых секретных чатах</label>
        <div style="margin-top:4px">
          <div style="font-size:13px;color:var(--dim);margin-bottom:6px">Чёрный список (<span id="blocked-count">0</span>):</div>
          <div id="blocked-list" style="display:flex;flex-wrap:wrap;gap:6px"></div>
        </div>
      </div>
      <div class="stab" data-stab="network" style="display:none">
        <label>Адрес сервера (host:port или URL)
          <input type="text" data-key="server_addr">
        </label>
        <label class="chk"><input type="checkbox" data-key="net_mode">Сетевой режим (обмен через сервер)</label>
        <label>Интервал опроса сервера (мс)
          <input type="number" data-key="poll_interval" min="500" max="60000" step="500">
        </label>
        <label class="chk"><input type="checkbox" data-key="ble_mode">Bluetooth LE — общение рядом без интернета</label>
        <p class="hint">По Bluetooth сообщения идут напрямую собеседнику в радиусе ~10–30 м. Файлы по Bluetooth — до 256 КБ.</p>
      </div>
      <div class="stab" data-stab="appearance" style="display:none">
        <label>Тема оформления
          <select data-key="user_theme">
            <option value="dark">🌙 Тёмная</option>
            <option value="light">☀️ Светлая</option>
          </select>
        </label>
        <label>Цвет акцента
          <select data-key="accent_color">
            <option value="#5288c1">Синий (Telegram)</option>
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
            <option value="1">Градиент синий</option>
          </select>
        </label>
        <label>Скругление пузырей
          <select data-key="bubble_radius">
            <option value="sm">Малое</option>
            <option value="md">Среднее</option>
            <option value="lg">Большое</option>
          </select>
        </label>
        <label class="chk"><input type="checkbox" data-key="compact_mode">Компактный режим (меньше отступов)</label>
      </div>
      <div class="stab" data-stab="notifications" style="display:none">
        <label class="chk"><input type="checkbox" data-key="notify_on">Показывать уведомления</label>
        <label class="chk"><input type="checkbox" data-key="tray_notify">Уведомления в системном трее</label>
        <label class="chk"><input type="checkbox" data-key="notify_preview">Показывать текст сообщения в уведомлении</label>
        <label class="chk"><input type="checkbox" data-key="notify_sound">Звук уведомления</label>
      </div>
      <div class="stab" data-stab="behavior" style="display:none">
        <label class="chk"><input type="checkbox" data-key="send_on_enter">Отправка по Enter (Ctrl+Enter — перенос строки)</label>
        <label class="chk"><input type="checkbox" data-key="save_drafts">Сохранять черновики между чатами</label>
      </div>
      <div class="stab" data-stab="advanced" style="display:none">
        <p class="hint">Папка с данными:<br><b id="data-dir-path"></b></p>
        <button class="btn-secondary" onclick="enqueue('export_data',{})">📤 Экспортировать данные (JSON)</button>
        <button class="btn-secondary" onclick="enqueue('open_data_dir',{})">📂 Открыть папку с данными</button>
        <button class="btn-danger" onclick="enqueue('clear_all_data',{})">🗑 Удалить все данные</button>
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
      <button class="btn-secondary" id="contact-add-btn">➕ Добавить контакт</button>
      <button class="btn-secondary" onclick="document.getElementById('contacts-modal').classList.remove('show')">Закрыть</button>
    </div>
  </div>
</div>

<div class="ctx-menu" id="ctx"></div>

<script>%%QWEBCHANNEL%%</script>
<script>
var CUR='',BR=null,PENDING=[],DT=null,STICK=true,SR=[],SI=-1,SETTINGS={},APP_LOCKED=false;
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
function filterChats(){var q=$('search').value.trim().toLowerCase();$('swrap').classList.toggle('has',!!q);
 document.querySelectorAll('.chat-item').forEach(function(it){
  it.style.display=(!q||(it.dataset.search||'').toLowerCase().indexOf(q)>=0)?'':'none';});}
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

/* Lock screen */
function setLockScreen(locked){
 APP_LOCKED=!!locked;
 $('lock-screen').classList.toggle('show',APP_LOCKED);
 if(APP_LOCKED){$('lock-inp').value='';$('lock-err').textContent='';setTimeout(function(){$('lock-inp').focus();},50);}
}
function submitUnlock(){
 enqueue('unlock',{code:$('lock-inp').value});
}
function unlockFailed(){
 $('lock-err').textContent='Неверный код-пароль';
 $('lock-inp').select();
}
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

/* HTML Профиль */
function showProfileModal(p){
 $('prof-modal-title').textContent=p.is_self?'Мой профиль':(p.is_secret?'Секретный чат':'Профиль');
 var html='<div class="profile-card"><div class="profile-hero">'+p.avatar_html+
  '<div class="profile-hero-info"><div class="profile-hero-name">'+esc(p.display_name)+'</div>'+
  '<div class="profile-hero-sub">'+esc(p.status||'')+'</div></div></div><div class="profile-rows">';
 if(p.username){
  html+='<div class="prow"><div class="prow-lbl">Имя пользователя</div><div class="prow-val link">@'+esc(p.username)+'</div></div>';
 }
 if(p.full_name){
  html+='<div class="prow"><div class="prow-lbl">Имя и фамилия</div><div class="prow-val">'+esc(p.full_name)+'</div></div>';
 }
 if(p.bio){
  html+='<div class="prow"><div class="prow-lbl">О себе</div><div class="prow-val">'+esc(p.bio)+'</div></div>';
 }
 if(p.is_secret){
  html+='<div class="prow"><div class="prow-lbl">Ключ шифрования (E2E)</div><div class="prow-val" style="font-size:18px">'+esc(p.fingerprint||'Ожидание обмена ключами...')+'</div></div>';
  html+='<div class="prow"><div class="prow-lbl">Таймер самоуничтожения</div><div class="prow-val">'+esc(p.ttl_label||'Выключен')+'</div></div>';
 }
 if(p.shared_groups&&p.shared_groups.length){
  html+='<div class="prow"><div class="prow-lbl">Общие группы ('+p.shared_groups.length+')</div><div class="prow-val">'+esc(p.shared_groups.join(', '))+'</div></div>';
 }
 if(p.stats){
  html+='<div class="prow"><div class="prow-lbl">Статистика</div><div class="prow-val">'+esc(p.stats)+'</div></div>';
 }
 html+='</div><div class="modal-actions">';
 if(p.is_self){
  html+='<button class="btn-primary" onclick="$(\'profile-modal\').classList.remove(\'show\');enqueue(\'settings\',{tab:\'profile\'})">✏ Редактировать профиль</button>';
 } else {
  if(p.cid){
   html+='<button class="btn-secondary" onclick="$(\'profile-modal\').classList.remove(\'show\');enqueue(\'open\',{cid:\''+esc(p.cid)+'\'})">💬 Открыть чат</button>';
  }
  if(p.is_secret){
   html+='<button class="btn-secondary" onclick="$(\'profile-modal\').classList.remove(\'show\');enqueue(\'secret_ttl\',{})">⏱ Таймер</button>';
  }
  if(p.can_block){
   html+='<button class="'+(p.is_blocked?'btn-secondary':'btn-danger')+'" onclick="$(\'profile-modal\').classList.remove(\'show\');enqueue(\'toggle_block\',{target:\''+esc(p.block_target)+'\'})">'+(p.is_blocked?'🔓 Разблокировать':'🚫 Заблокировать')+'</button>';
  }
 }
 html+='<button class="btn-secondary" onclick="$(\'profile-modal\').classList.remove(\'show\')">Закрыть</button></div></div>';
 $('prof-modal-body').innerHTML=html;
 $('profile-modal').classList.add('show');
}

/* HTML Управление группой */
function showGroupModal(g){
 var canEdit = g.is_owner || g.is_admin || !g.only_admins_edit;
 var html='<div class="grp-card">';
 html+='<div class="grp-section"><div class="grp-sec-title">Основные сведения</div>';
 html+='<label>Название группы<input type="text" id="gm-name" value="'+esc(g.name)+'" '+(canEdit?'':'disabled')+'></label>';
 html+='<label>Описание группы<textarea id="gm-desc" rows="2" placeholder="Правила и тема группы..." '+(canEdit?'':'disabled')+'>'+esc(g.description||'')+'</textarea></label>';
 html+='</div>';

 html+='<div class="grp-section"><div class="grp-sec-title">Права участников</div>';
 html+='<label class="chk"><input type="checkbox" id="gm-adm-edit" '+(g.only_admins_edit?'checked':'')+' '+(g.is_owner?'':'disabled')+'>Только администраторы могут менять название и описание</label>';
 html+='<label class="chk"><input type="checkbox" id="gm-adm-pin" '+(g.only_admins_pin?'checked':'')+' '+(g.is_owner?'':'disabled')+'>Только администраторы могут закреплять сообщения</label>';
 html+='<label class="chk"><input type="checkbox" id="gm-allow-media" '+(g.allow_media!==false?'checked':'')+' '+(g.is_owner?'':'disabled')+'>Разрешить участникам отправку файлов</label>';
 html+='</div>';

 html+='<div class="grp-section"><div class="grp-sec-title">Участники ('+g.members.length+')</div>';
 if(g.is_owner || g.is_admin){
  html+='<div class="inline-add"><input type="text" id="gm-add-inp" placeholder="Логин (@username) нового участника...">'+
        '<button class="btn-primary" onclick="groupAddMember(\''+esc(g.cid)+'\')">Добавить</button></div>';
 }
 html+='<div class="member-list">';
 g.members.forEach(function(m){
  var roleBadge = m.role==='owner' ? '<span class="member-role owner">Владелец</span>' :
                  (m.role==='admin' ? '<span class="member-role">Админ</span>' : '');
  html+='<div class="member-row"><div class="member-info"><span>'+esc(m.name)+'</span>'+roleBadge+'</div><div class="member-btns">';
  if(!m.is_self && g.is_owner){
   html+='<button class="btn-secondary" onclick="enqueue(\'group_toggle_admin\',{cid:\''+esc(g.cid)+'\',member:\''+esc(m.raw)+'\'})">'+(m.role==='admin'?'Снять админа':'Сделать админом')+'</button>';
  }
  if(!m.is_self && (g.is_owner || (g.is_admin && m.role==='member'))){
   html+='<button class="btn-danger" onclick="enqueue(\'group_kick\',{cid:\''+esc(g.cid)+'\',member:\''+esc(m.raw)+'\'})">Удалить</button>';
  }
  html+='</div></div>';
 });
 html+='</div></div>';

 html+='<div class="modal-actions">';
 html+='<button class="btn-danger" style="margin-right:auto" onclick="$(\'group-modal\').classList.remove(\'show\');enqueue(\'group_leave\',{cid:\''+esc(g.cid)+'\'})">🚪 Покинуть группу</button>';
 if(canEdit || g.is_owner){
  html+='<button class="btn-primary" onclick="saveGroupSettings(\''+esc(g.cid)+'\')">Сохранить</button>';
 }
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
 enqueue('group_save',{
  cid:cid,
  name:$('gm-name').value,
  description:$('gm-desc').value,
  only_admins_edit:$('gm-adm-edit').checked,
  only_admins_pin:$('gm-adm-pin').checked,
  allow_media:$('gm-allow-media').checked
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
  b.textContent='✕ '+u;b.title='Разблокировать';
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
  var n=document.createElement('span');n.className='contact-name';n.textContent=c.name;it.appendChild(n);
  var b0=document.createElement('button');b0.textContent='Профиль';
  b0.onclick=function(){$('contacts-modal').classList.remove('show');enqueue('open_profile',{cid:c.cid});};
  var b1=document.createElement('button');b1.textContent='Написать';
  b1.onclick=function(){$('contacts-modal').classList.remove('show');enqueue('open',{cid:c.cid});};
  var b2=document.createElement('button');b2.textContent='Удалить';
  b2.onclick=function(){enqueue('contact_delete',{cid:c.cid});};
  it.appendChild(b0);it.appendChild(b1);it.appendChild(b2);L.appendChild(it);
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
 $('me').innerHTML=s.me;$('net-label').textContent=s.netLabel;if(s.bleLabel!=null)$('ble-label').textContent=s.bleLabel;$('theme-label').textContent=s.themeLabel;
 $('chat-list').innerHTML=s.sidebar;filterChats();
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
$('search').addEventListener('input',filterChats);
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
  else if(document.activeElement===$('search')&&$('search').value){$('search').value='';filterChats();}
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
 if(t.closest('#sclear')){$('search').value='';filterChats();$('search').focus();return;}
 if(t.closest('#sbtn')){openSearch();return;}
 if(t.closest('#sclose')){closeSearch();return;}
 if(t.closest('#sup')){stepSearch(1);return;}
 if(t.closest('#sdown')){stepSearch(-1);return;}
 if(t.closest('#sdbtn')){toBottom();return;}
 if(x=t.closest('[data-jump]')){jump(x.dataset.jump);return;}
 if(x=t.closest('[data-open]')){act('open_file',{mid:+x.dataset.open});return;}
 if(x=t.closest('.react')){act('react',{mid:+x.dataset.mid,r:x.dataset.r});return;}
 if(x=t.closest('.chat-item')){act('open',{cid:x.dataset.cid});return;}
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
 if(x=t.closest('.chat-item')){act('ctx_chat',{cid:x.dataset.cid,x:e.clientX,y:e.clientY});return;}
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
    s = re.sub(r"(?<![\w_])_(?!_)([^_\n]+?)_(?![\w_])", r"<i>\1</i>", s, flags=re.S)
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
    f.setPixelSize(34)
    f.setBold(True)
    p.setFont(f)
    p.drawText(pm.rect(), Qt.AlignCenter, "✈")
    p.end()
    return QIcon(pm)


def load_qwebchannel_js():
    f = QFile(":/qtwebchannel/qwebchannel.js")
    if f.open(QIODevice.ReadOnly):
        js = bytes(f.readAll()).decode("utf-8")
        f.close()
        return js.replace("</script", "<\\/script")
    return 'document.write(\'<script src="qrc:///qtwebchannel/qwebchannel.js"><\\/script>\')'


# ================= Bluetooth Low Energy (без интернета) =================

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
            if not f.cancelled() and f.exception() is not None:
                print("[ble] send failed:", f.exception())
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
        server_err = ""
        try:
            await self._start_server()
        except Exception as e:  # noqa: BLE001
            server_err = f"{type(e).__name__}: {e}"
            self._server = None
        if server_err:
            self.state_changed.emit("error", "Не удалось запустить приём (GATT-сервер): " + server_err +
                                    "\nОтправка соседям будет работать, приём — нет.")
        else:
            self.state_changed.emit("ok", "")
        fails = 0
        while not self._stop.is_set():
            try:
                await self._scan_cycle()
                fails = 0
            except Exception as e:  # noqa: BLE001
                fails += 1
                print("[ble] scan error:", e)
                if fails == 3:
                    self.state_changed.emit("error", f"Ошибка сканирования: {type(e).__name__}: {e}")
            try:
                await asyncio.wait_for(self._stop.wait(), BLE_SCAN_PAUSE + min(fails, 5) * 2)
            except asyncio.TimeoutError:
                pass
        if self._server:
            try:
                await self._server.stop()
            except Exception:  # noqa: BLE001
                pass
        self.state_changed.emit("stopped", "")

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
            except (zlib.error, UnicodeDecodeError, ValueError) as e:
                print("[ble] bad message:", e)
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
        except Exception as e:  # noqa: BLE001
            print("[ble] info read failed:", getattr(dev, "address", dev), e)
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

        # Профиль: раздельные имя, фамилия, username
        self.first_name = "Я"
        self.last_name = ""
        self.username = ""
        self.user_bio = ""

        # Конфиденциальность
        self.priv_last_seen = "all"
        self.priv_profile = "all"
        self.priv_groups = "all"
        self.passcode = ""
        self.blocked_users = []
        self.secret_default_self_destruct = False
        self.app_locked = False

        # Сеть и внешний вид
        self.user_theme = "dark"
        self.server_addr = DEFAULT_SERVER
        self.net_mode = False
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
        self._net_ok = True
        self._dirty = False
        self._notified_cid = None

        self._pending_modal = None
        self._pending_ctx = None

        self.ble = None
        self.ble_peers = {}
        self._ble_cbs = {}
        self._ble_names = {}
        self._ble_present = frozenset()

        os.makedirs(MEDIA_DIR, exist_ok=True)
        self.load_data()
        self._ensure_saved_chat()
        if self.passcode:
            self.app_locked = True

        self.app_icon = make_app_icon()
        self.nam = QNetworkAccessManager(self)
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

        # Таймер проверки самоуничтожения сообщений в секретных чатах (каждую секунду)
        self.ttl_timer = QTimer(self)
        self.ttl_timer.timeout.connect(self._tick_secret_ttl)
        self.ttl_timer.start(1000)

        if self.ble_mode:
            if BLE_AVAILABLE:
                QTimer.singleShot(800, self._ble_start)
            else:
                self.ble_mode = False

        self.loadFinished.connect(self._on_loaded)
        self.setHtml(self.page_html(), QUrl.fromLocalFile(BASE_DIR + os.sep))

    @property
    def display_name(self):
        full = f"{self.first_name} {self.last_name}".strip()
        return full or self.username or "Я"

    @property
    def network_id(self):
        """Уникальный логин для маршрутизации в сети и по BLE."""
        return (self.username or self.display_name).strip().lstrip("@")

    # ============ хранение ============

    def load_data(self):
        try:
            with open(DATA_FILE, "r", encoding="utf-8") as f:
                data = json.load(f)
        except (FileNotFoundError, json.JSONDecodeError, OSError):
            return
        if not isinstance(data, dict):
            return
        self.chats = data.get("chats", {}) if isinstance(data.get("chats"), dict) else {}

        # Миграция старого user_name -> first_name / last_name / username
        if "first_name" in data or "last_name" in data or "username" in data:
            self.first_name = str(data.get("first_name") or "Я").strip()
            self.last_name = str(data.get("last_name") or "").strip()
            self.username = str(data.get("username") or "").strip().lstrip("@")
        else:
            legacy = str(data.get("user_name") or "Я").strip()
            parts = legacy.split(" ", 1)
            self.first_name = parts[0] or "Я"
            self.last_name = parts[1] if len(parts) > 1 else ""
            self.username = "" if legacy == "Я" else legacy

        self.user_bio = str(data.get("user_bio") or "")
        self.priv_last_seen = str(data.get("priv_last_seen") or "all")
        self.priv_profile = str(data.get("priv_profile") or "all")
        self.priv_groups = str(data.get("priv_groups") or "all")
        self.passcode = str(data.get("passcode") or "")
        self.blocked_users = [str(x) for x in data.get("blocked_users", []) if isinstance(x, str)]
        self.secret_default_self_destruct = bool(data.get("secret_default_self_destruct", False))

        self.user_theme = "light" if data.get("user_theme") == "light" else "dark"
        self.server_addr = data.get("server_addr") or DEFAULT_SERVER
        self.net_mode = bool(data.get("net_mode", bool(data.get("net_enabled"))))
        self.ble_mode = bool(data.get("ble_mode", False))
        self.poll_interval = int(data.get("poll_interval") or 2000)
        self.accent_color = str(data.get("accent_color") or "#5288c1")
        self.font_size = str(data.get("font_size") or "md")

        # Удалённые темы/обои (2, 3, 4) автоматически сбрасываются на 0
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
        for k, v in (("unread", 0), ("members", []), ("admins", []), ("owner", ""),
                     ("description", ""), ("only_admins_edit", False), ("only_admins_pin", False),
                     ("allow_media", True), ("pinned", False), ("muted", False),
                     ("draft", ""), ("last_read_id", 0), ("last_ts", 0), ("last_seen", 0),
                     ("pinned_msg", None), ("peer_username", ""), ("peer_bio", ""),
                     ("ttl", 0), ("dh_priv", ""), ("dh_pub", ""), ("peer_dh_pub", ""), ("shared_key", "")):
            c.setdefault(k, v)
        if c["kind"] == "group" and not c.get("owner"):
            c["owner"] = self.network_id
        c.pop("typing", None)
        out, max_id, used = [], 0, set()
        for m in c.get("messages", []):
            if isinstance(m, list):
                m = {"kind": m[0] if m else "in", "text": m[1] if len(m) > 1 else "",
                     "time": m[2] if len(m) > 2 else "", "quote": m[3] if len(m) > 3 else ""}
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
            for k, v in (("quote", ""), ("quote_author", ""), ("reply_id", None), ("edited", False),
                         ("forwarded", False), ("forwarded_from", ""), ("sender", ""),
                         ("reaction", ""), ("file", None), ("expires_at", 0)):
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
                    "first_name": self.first_name, "last_name": self.last_name,
                    "username": self.username, "user_name": self.network_id,
                    "user_bio": self.user_bio,
                    "priv_last_seen": self.priv_last_seen, "priv_profile": self.priv_profile,
                    "priv_groups": self.priv_groups, "passcode": self.passcode,
                    "blocked_users": self.blocked_users,
                    "secret_default_self_destruct": self.secret_default_self_destruct,
                    "user_theme": self.user_theme, "server_addr": self.server_addr,
                    "net_mode": self.net_mode, "ble_mode": self.ble_mode,
                    "poll_interval": self.poll_interval,
                    "accent_color": self.accent_color,
                    "font_size": self.font_size, "wallpaper": self.wallpaper,
                    "compact_mode": self.compact_mode, "bubble_radius": self.bubble_radius,
                    "notify_on": self.notify_on, "tray_notify": self.tray_notify,
                    "notify_preview": self.notify_preview, "notify_sound": self.notify_sound,
                    "send_on_enter": self.send_on_enter, "save_drafts": self.save_drafts,
                    "seen": self.seen[-3000:],
                }, f, ensure_ascii=False, indent=1)
            os.replace(tmp, DATA_FILE)
        except OSError as e:
            print("[save] failed:", e)

    # ============ секретные чаты: ключи и самоуничтожение ============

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
        except ValueError as e:
            print("[secret] DH error:", e)

    def _secret_key_bytes(self, c):
        sk_hex = c.get("shared_key")
        if sk_hex:
            try:
                return bytes.fromhex(sk_hex)
            except ValueError:
                pass
        pair = ":".join(sorted([self.network_id, c["name"]]))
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

    # ============ сообщения: модель ============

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
            label = "🖼 Фото" if mime.startswith("image/") else ("📎 " + f.get("name", "Файл"))
            return label + (", " + text if text else "")
        return text

    # ============ HTML ============

    def page_html(self):
        page = PAGE
        for k, v in ICONS.items():
            page = page.replace(f"%%{k}%%", v)
        emoji = "".join(f'<button data-e="{esc(e)}">{e}</button>' for e in EMOJIS)
        return page.replace("%%EMOJIS%%", emoji).replace("%%QWEBCHANNEL%%", load_qwebchannel_js())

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
        if kind == "group":
            n = len(c.get("members", [])) + 1
            return f"{n} {plural(n, 'участник', 'участника', 'участников')}", False
        if c["name"] in self.blocked_users:
            return "заблокирован(а)", False
        if self.priv_last_seen == "nobody":
            return "был(а) недавно", False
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
            return '<div class="empty-list">Чатов пока нет.<br>Откройте меню ☰ → «Новый чат».</div>'
        order = sorted(self.chats.items(),
                       key=lambda kv: (not kv[1].get("pinned"), -kv[1].get("last_ts", 0)))
        items = []
        for cid, c in order:
            msgs = c["messages"]
            last = msgs[-1] if msgs else None
            active = cid == self.current
            group = c.get("kind") == "group"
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
                preview = "Секретный чат создан" if secret else "Нет сообщений"
            time_html = ""
            if last:
                ticks = self._ticks(last) if last["kind"] == "out" and c.get("kind") != "saved" else ""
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
            search = esc((c["name"] + " " + " ".join(m.get("text", "") for m in msgs[-200:]))[:4000])
            items.append(
                f'<div class="chat-item{" active" if active else ""}" data-cid="{esc(cid)}" data-search="{search}">'
                f'{self._avatar(c)}<div class="chat-info">'
                f'<div class="chat-row"><div class="chat-name{" secret" if secret else ""}">{lock_ic}<span>{esc(c["name"])}</span>{mute}</div>'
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
        if secret:
            status = ("🔒 сквозное шифрование" + (f" · {status}" if status else ""))
        mute = f'<span class="mute-ic">{ICONS["MUTE"]}</span>' if c.get("muted") else ""
        lock_ic = f'<span class="sec-ic">{ICONS["LOCK"]}</span>' if secret else ""
        return (f'{self._avatar(c, "sm")}<div class="hdr-text">'
                f'<div class="peer-name{" secret" if secret else ""}">{lock_ic}{esc(c["name"])}{mute}</div>'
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
            parts.append(f'<div class="sender sc{sc}">{esc(m["sender"])}</div>')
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
        ticks = self._ticks(m) if kind == "out" and c.get("kind") != "saved" else ""
        edited = "изменено " if m.get("edited") else ""
        via = '<span class="via" title="Bluetooth">ᛒ</span>' if m.get("via") == "ble" else ""
        exp = float(m.get("expires_at") or 0)
        ttl_html = ""
        if exp > 0:
            rem = max(1, int(exp - time.time()))
            ttl_html = f'<span class="ttl-badge" title="Самоуничтожение">⏱{rem}с</span>'
        sp = ("spacer" + (" s-out" if ticks else "") + (" s-ed" if edited else "")
              + (" s-ble" if via else "") + (" s-ttl" if ttl_html else ""))
        parts.append(f'<span class="{sp}"></span><span class="meta">{ttl_html}{via}{edited}{esc(m.get("time", ""))}{ticks}</span>')
        cls = f"message {kind}" + (" tail" if tail else "") + (" jumbo" if jumbo else "")
        return (f'<div class="row {kind}{" gap" if gap else ""}">'
                f'<div class="{cls}" data-mid="{mid}">{"".join(parts)}</div></div>')

    def messages_html(self):
        c = self.chats.get(self.current)
        if not c:
            return ""
        msgs = c["messages"]
        if not msgs:
            if c.get("kind") == "saved":
                return ('<div class="empty-chat"><b>Избранное</b><br>Пересылайте сюда сообщения,<br>'
                        'храните файлы и заметки.</div>')
            if c.get("kind") == "secret":
                return ('<div class="empty-chat"><b>🔒 Секретный чат</b><br>'
                        '• Сквозное E2E-шифрование сообщений<br>'
                        '• Запрет пересылки сообщений<br>'
                        '• Таймер самоуничтожения (⏱ в шапке)</div>')
            return '<div class="empty-chat">Здесь пока ничего нет…<br>Отправьте сообщение 👋</div>'
        group = c.get("kind") == "group"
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

    # ============ мост ============

    def _on_loaded(self, ok):
        self.loaded = True

    def _update_title(self):
        n = sum(c.get("unread", 0) for c in self.chats.values() if not c.get("muted"))
        title = "Мессенджер" + (f" ({n})" if n else "")
        if self.net_mode and not self._net_ok:
            title += " — соединение…"
        self.win.setWindowTitle(title)
        if self.tray:
            self.tray.setToolTip(title)

    def refresh(self, set_input=False, scroll="keep", focus=False):
        self._update_title()
        if not self.ready:
            return
        if self.current not in self.chats:
            self.current = None
        c = self.chats.get(self.current)
        modes = (["Сеть"] if self.net_mode else []) + (["Bluetooth"] if self.ble_mode else [])
        sub_parts = []
        if self.username:
            sub_parts.append("@" + self.username)
        sub_parts.append(" · ".join(modes) if modes else "Локально")
        me_html = (f'{self._self_avatar("sm")}<div class="me-info">'
                   f'<div class="me-name">{esc(self.display_name)}</div>'
                   f'<span class="me-sub">{esc(" · ".join(sub_parts))}</span></div>')
        state = {
            "cur": self.current or "", "theme": self.user_theme,
            "locked": self.app_locked, "has_passcode": bool(self.passcode),
            "me": me_html,
            "netLabel": "Сеть: включена" if self.net_mode else "Сеть: выключена",
            "bleLabel": "Bluetooth: включён" if self.ble_mode else "Bluetooth: выключен",
            "themeLabel": "Дневной режим" if self.user_theme == "dark" else "Ночной режим",
            "sidebar": self.sidebar_html(), "input": None, "scroll": scroll, "focus": focus,
            "compact": self.compact_mode, "wall": self.wallpaper,
            "accent": self.accent_color, "font_size": self.font_size, "radius": self.bubble_radius,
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
                "header": self.header_html(), "msgs": self.messages_html(), "bar": bar,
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

    # ============ HTML-диалоги ============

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

    # ============ блокировка ============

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

    # ============ проверка возможности отправки ============

    def _can_send_to(self, cid):
        c = self.chats.get(cid)
        if not c:
            return False
        if c.get("kind") == "saved":
            return True
        if c["name"] in self.blocked_users:
            self.show_info("Пользователь заблокирован", f"Сначала разблокируйте «{c['name']}» в его профиле.")
            return False
        if not self.net_mode and not self.ble_mode:
            self.show_info(
                "Нет канала связи",
                "Включите сетевой режим (меню ☰ → Сеть)\n"
                "или Bluetooth для общения рядом без интернета (меню ☰ → Bluetooth).")
            return False
        if not self.net_mode and c.get("kind") in ("chat", "secret") and not self._ble_addr_for(c["name"]):
            self.show_info(
                "Собеседника нет рядом",
                f"«{c['name']}» сейчас не виден по Bluetooth.\n\n"
                "Убедитесь, что у него открыт мессенджер с включённым Bluetooth\n"
                "и он в радиусе ~10–30 м.")
        return True

    # ============ действия из интерфейса ============

    def act_ready(self, d):
        self.ready = True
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
        if c.get("kind") == "group" and c.get("only_admins_pin"):
            if c.get("owner") != self.network_id and self.network_id not in c.get("admins", []):
                self.show_info("Группа", "Только администраторы могут откреплять сообщения.")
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
        c = self.chats.get(self.current)
        if c and c.get("kind") == "group" and not c.get("allow_media", True):
            if c.get("owner") != self.network_id and self.network_id not in c.get("admins", []):
                self.show_info("Группа", "В этой группе отправка файлов разрешена только администраторам.")
                return
        if not self._can_send_to(self.current):
            return
        paths, _ = QFileDialog.getOpenFileNames(self, "Отправить файлы")
        self.attach_paths(paths)

    def act_newchat(self, d):
        def done(name):
            if not name:
                return
            name = name.strip().lstrip("@")
            if name:
                self.open_chat(self.find_by_name(name, "chat") or self.create_chat(name))
        self.ask_text("Новый чат", "Логин (@username) или имя контакта:", "", done)

    def act_newsecret(self, d):
        def done(name):
            if not name:
                return
            name = name.strip().lstrip("@")
            if not name:
                return
            cid = self.find_by_name(name, "secret")
            if not cid:
                cid = self.create_chat(name, kind="secret")
                c = self.chats[cid]
                self._init_secret_keys(c)
                if self.secret_default_self_destruct:
                    c["ttl"] = 60
                self._add_sys_msg(cid, "🔒 Создан секретный чат со сквозным E2E-шифрованием.")
                self.save_data()
            self.open_chat(cid)
        self.ask_text("Новый секретный чат", "Логин (@username) собеседника:", "", done)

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
        items = [{"type": "item", "id": k, "label": ("✓ " if int(k.split("_")[1]) == cur_ttl else "   ") + lbl}
                 for k, lbl in options]

        def chosen(dd):
            val = dd.get("id", "")
            if not val.startswith("ttl_"):
                return
            sec = int(val.split("_")[1])
            c["ttl"] = sec
            msg_txt = "⏱ Таймер самоуничтожения выключен." if sec == 0 else f"⏱ Установлен таймер самоуничтожения: {fmt_ttl(sec)}."
            self._add_sys_msg(self.current, msg_txt)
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

            def on_members(raw):
                if raw is None:
                    return
                me = self.network_id
                members = [x.strip().lstrip("@") for x in raw.split(",")
                           if x.strip().lstrip("@") and x.strip().lstrip("@") != me]
                if not members:
                    self.show_info("Создать группу", "Нужен хотя бы один участник.")
                    return
                cid = self.find_by_name(name, "group") or self.create_chat(name, members=members)
                self.save_data()
                self.open_chat(cid)
            self.ask_text("Создать группу", "Участники (логины через запятую):", "", on_members)
        self.ask_text("Создать группу", "Название группы:", "", on_name)

    def act_contacts(self, d):
        lst = [{"cid": cid, "name": c["name"]}
               for cid, c in sorted(self.chats.items(), key=lambda kv: kv[1]["name"].lower())
               if c.get("kind") == "chat"]
        self.page().runJavaScript(f"showContacts({json.dumps(lst, ensure_ascii=False)});")

    def act_contact_new(self, d):
        def done(name):
            if not name or not name.strip():
                return
            name = name.strip().lstrip("@")
            if self.find_by_name(name, "chat"):
                self.show_info("Контакты", "Такой контакт уже есть.")
                return
            self.create_chat(name)
            self.save_data()
            self.refresh()
            self.act_contacts({})
        self.ask_text("Новый контакт", "Логин (@username) или имя:", "", done)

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
        self.ask_confirm("Удалить контакт", f"Удалить «{c['name']}» вместе с историей?", done)

    def _with_name(self, title, then):
        if self.network_id not in ("", "Я"):
            then()
            return

        def done(name):
            if not name or not name.strip():
                return
            clean = name.strip().lstrip("@")
            self.username = clean
            if self.first_name in ("", "Я"):
                self.first_name = clean
            if self.ble:
                self.ble.set_name(self.network_id)
            then()
        self.ask_text(title, "Укажите уникальный @username — по нему вам пишут:", "", done)

    def act_toggle_net(self, d):
        if not self.net_mode and self.network_id in ("", "Я"):
            def on():
                self.net_mode = True
                self._net_ok = True
                self.save_data()
                self.refresh()
            self._with_name("Сеть", on)
            return
        self.net_mode = not self.net_mode
        self._net_ok = True
        self.save_data()
        self.refresh()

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
            "user_theme": self.user_theme, "server_addr": self.server_addr,
            "net_mode": self.net_mode, "ble_mode": self.ble_mode, "poll_interval": self.poll_interval,
            "accent_color": self.accent_color, "font_size": self.font_size,
            "wallpaper": self.wallpaper, "compact_mode": self.compact_mode,
            "bubble_radius": self.bubble_radius,
            "notify_on": self.notify_on, "tray_notify": self.tray_notify,
            "notify_preview": self.notify_preview, "notify_sound": self.notify_sound,
            "send_on_enter": self.send_on_enter, "save_drafts": self.save_drafts,
            "data_dir": BASE_DIR,
        }
        self.page().runJavaScript(f"showSettings({json.dumps(data, ensure_ascii=False)},{json.dumps(tab)});")

    def act_save_settings(self, d):
        old_id = self.network_id
        self.first_name = str(d.get("first_name") or "Я").strip() or "Я"
        self.last_name = str(d.get("last_name") or "").strip()
        self.username = str(d.get("username") or "").strip().lstrip("@")
        if self.ble and self.network_id != old_id:
            self.ble.set_name(self.network_id)
        self.user_bio = str(d.get("user_bio") or "").strip()

        self.priv_last_seen = str(d.get("priv_last_seen") or "all")
        self.priv_profile = str(d.get("priv_profile") or "all")
        self.priv_groups = str(d.get("priv_groups") or "all")
        self.passcode = str(d.get("passcode") or "").strip()
        self.secret_default_self_destruct = bool(d.get("secret_default_self_destruct"))

        self.user_theme = "light" if d.get("user_theme") == "light" else "dark"
        self.server_addr = str(d.get("server_addr") or DEFAULT_SERVER).strip() or DEFAULT_SERVER
        self.net_mode = bool(d.get("net_mode"))
        want_ble = bool(d.get("ble_mode"))
        self.poll_interval = max(500, min(60000, int(d.get("poll_interval") or 2000)))
        self.accent_color = str(d.get("accent_color") or "#5288c1")
        self.font_size = str(d.get("font_size") or "md")
        wp = str(d.get("wallpaper") or "0")
        self.wallpaper = wp if wp in ("0", "1") else "0"
        self.compact_mode = bool(d.get("compact_mode"))
        self.bubble_radius = str(d.get("bubble_radius") or "md")
        self.notify_on = bool(d.get("notify_on"))
        self.tray_notify = bool(d.get("tray_notify"))
        self.notify_preview = bool(d.get("notify_preview"))
        self.notify_sound = bool(d.get("notify_sound"))
        self.send_on_enter = bool(d.get("send_on_enter", True))
        self.save_drafts = bool(d.get("save_drafts", True))
        self.poll_timer.setInterval(self.poll_interval)
        self._net_ok = True
        self.save_data()
        self.refresh()
        if want_ble != self.ble_mode:
            self.act_toggle_ble({})
        elif (self.net_mode or self.ble_mode) and self.network_id == "Я":
            self.show_info("Настройки", "Для Сети и Bluetooth укажите уникальный @username в профиле.")

    # ============ HTML Профиль ============

    def act_my_profile(self, d):
        full = f"{self.first_name} {self.last_name}".strip()
        groups_cnt = sum(1 for c in self.chats.values() if c.get("kind") == "group")
        secrets_cnt = sum(1 for c in self.chats.values() if c.get("kind") == "secret")
        payload = {
            "is_self": True,
            "avatar_html": self._self_avatar("lg"),
            "display_name": self.display_name,
            "full_name": full,
            "username": self.username,
            "bio": self.user_bio or "Не указано",
            "status": "в сети" if (self.net_mode or self.ble_mode) else "локальный режим",
            "stats": f"Групп: {groups_cnt} · Секретных чатов: {secrets_cnt}",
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
        if kind == "group":
            self.act_manage_group({"cid": cid})
            return
        shared = [g["name"] for g in self.chats.values()
                  if g.get("kind") == "group" and c["name"] in g.get("members", [])]
        files = sum(1 for m in c["messages"] if m.get("file"))
        is_secret = kind == "secret"
        fp = key_fingerprint_emojis(self._secret_key_bytes(c)) if is_secret else ""
        payload = {
            "is_self": False,
            "cid": cid,
            "avatar_html": self._avatar(c, "lg"),
            "display_name": c["name"],
            "username": c.get("peer_username") or c["name"],
            "bio": c.get("peer_bio") or "",
            "status": self._status(c)[0],
            "is_secret": is_secret,
            "fingerprint": fp,
            "ttl_label": fmt_ttl(c.get("ttl", 0)),
            "shared_groups": shared,
            "stats": f"Сообщений: {len(c['messages'])}, файлов: {files}",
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

    # ============ HTML Управление группой ============

    def act_manage_group(self, d):
        cid = d.get("cid") or self.current
        c = self.chats.get(cid)
        if not c or c.get("kind") != "group":
            return
        me = self.network_id
        owner = c.get("owner") or me
        admins = set(c.get("admins", []))
        members_ui = [{"name": f"{self.display_name} (@{me})" if self.username else self.display_name,
                       "raw": me, "is_self": True,
                       "role": "owner" if owner == me else ("admin" if me in admins else "member")}]
        for m in c.get("members", []):
            if m == me:
                continue
            role = "owner" if m == owner else ("admin" if m in admins else "member")
            members_ui.append({"name": m, "raw": m, "is_self": False, "role": role})
        payload = {
            "cid": cid,
            "name": c["name"],
            "description": c.get("description", ""),
            "is_owner": owner == me,
            "is_admin": me in admins,
            "only_admins_edit": bool(c.get("only_admins_edit")),
            "only_admins_pin": bool(c.get("only_admins_pin")),
            "allow_media": bool(c.get("allow_media", True)),
            "members": members_ui,
        }
        self.page().runJavaScript(f"showGroupModal({json.dumps(payload, ensure_ascii=False)});")

    def act_group_save(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        if not c or c.get("kind") != "group":
            return
        me = self.network_id
        is_owner = (c.get("owner") or me) == me
        is_admin = me in c.get("admins", [])
        if is_owner or is_admin or not c.get("only_admins_edit"):
            new_name = str(d.get("name") or "").strip()
            if new_name:
                c["name"] = new_name
            c["description"] = str(d.get("description") or "").strip()
        if is_owner:
            c["only_admins_edit"] = bool(d.get("only_admins_edit"))
            c["only_admins_pin"] = bool(d.get("only_admins_pin"))
            c["allow_media"] = bool(d.get("allow_media", True))
        self.save_data()
        self.refresh()

    def act_group_add_member(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        member = str(d.get("member") or "").strip().lstrip("@")
        if not c or c.get("kind") != "group" or not member:
            return
        if member == self.network_id or member in c.get("members", []):
            self.show_info("Группа", "Этот пользователь уже состоит в группе.")
            return
        c["members"].append(member)
        self._add_sys_msg(cid, f"👤 {member} добавлен(а) в группу")
        self.save_data()
        self.refresh()
        self.act_manage_group({"cid": cid})

    def act_group_toggle_admin(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        member = str(d.get("member") or "")
        if not c or c.get("kind") != "group" or not member:
            return
        admins = c.setdefault("admins", [])
        if member in admins:
            admins.remove(member)
            self._add_sys_msg(cid, f"⬇ {member} больше не администратор")
        else:
            admins.append(member)
            self._add_sys_msg(cid, f"⭐ {member} назначен(а) администратором")
        self.save_data()
        self.refresh()
        self.act_manage_group({"cid": cid})

    def act_group_kick(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        member = str(d.get("member") or "")
        if not c or c.get("kind") != "group" or not member:
            return
        if member in c.get("members", []):
            c["members"].remove(member)
        if member in c.get("admins", []):
            c["admins"].remove(member)
        self._add_sys_msg(cid, f"🚫 {member} исключён(а) из группы")
        self.save_data()
        self.refresh()
        self.act_manage_group({"cid": cid})

    def act_group_leave(self, d):
        cid = d.get("cid")
        c = self.chats.get(cid)
        if not c or c.get("kind") != "group":
            return

        def done(ok):
            if not ok:
                return
            del self.chats[cid]
            if self.current == cid:
                self.current = None
            self.save_data()
            self.refresh()
        self.ask_confirm("Покинуть группу", f"Выйти из группы «{c['name']}» и удалить историю?", done)

    def act_export_data(self, d):
        dest, _ = QFileDialog.getSaveFileName(self, "Экспорт данных", "messenger_export.json",
                                               "JSON (*.json)")
        if not dest:
            return
        try:
            with open(dest, "w", encoding="utf-8") as f:
                json.dump({"chats": self.chats}, f, ensure_ascii=False, indent=1)
            self.show_info("Экспорт", f"Данные сохранены:\n{dest}")
        except OSError as e:
            self.show_info("Экспорт", f"Не удалось сохранить: {e}")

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
            self.show_info("Данные", "Все чаты удалены.")
        self.ask_confirm("Удалить всё?", "Будут удалены все чаты и сообщения. Настройки останутся.",
                         done)

    def act_about(self, d):
        self.show_info("Возможности", (
            "• Раздельный профиль: Имя, Фамилия, @username и HTML-карточка\n"
            "• Секретные чаты 🔒: E2E-шифрование (DH + HMAC-CTR), отпечаток ключа,\n"
            "  запрет пересылки и таймер самоуничтожения (⏱)\n"
            "• Управление группой 👥: роли (владелец/админ), права участников, описание\n"
            "• Конфиденциальность: код-пароль блокировки, скрытие статуса, чёрный список\n"
            "• Переписка через сервер (Сеть) или напрямую по Bluetooth LE (ᛒ)\n"
            "• **жирный**  __курсив__  ~~зачёркнутый~~  `код`  ||спойлер||"))

    def act_chat_menu(self, d):
        if self.current:
            self.show_chat_menu(self.current, in_chat=True, x=d.get("x", 400), y=d.get("y", 60))

    def act_ctx_chat(self, d):
        if d.get("cid") in self.chats:
            self.show_chat_menu(d["cid"], x=d.get("x", 200), y=d.get("y", 200))

    def act_ctx_msg(self, d):
        self.show_msg_menu(d.get("mid"), str(d.get("sel", "")),
                           x=d.get("x", 400), y=d.get("y", 300))

    # ============ чаты ============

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
            "owner": self.network_id if kind == "group" else "",
            "av": AV_COLORS[len(self.chats) % len(AV_COLORS)], "messages": [],
            "last_ts": datetime.datetime.now().timestamp(),
        }
        self._migrate_chat(cid, self.chats[cid])
        if kind == "secret":
            self._init_secret_keys(self.chats[cid])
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
        self.ask_confirm("Удаление", f"Удалить чат «{c['name']}» вместе с историей?", done)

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
        self.ask_confirm("Очистить историю", f"Удалить все сообщения в «{c['name']}»?", done)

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
            items.append({"type": "item", "id": "search", "label": "🔍 Поиск"})
        if c.get("kind") == "group":
            items.append({"type": "item", "id": "manage_group", "label": "⚙ Управление группой"})
        else:
            items.append({"type": "item", "id": "profile", "label": "🪪 Профиль"})
        if c.get("kind") == "secret":
            items.append({"type": "item", "id": "ttl", "label": f"⏱ Таймер ({fmt_ttl(c.get('ttl', 0))})"})
        items.append({"type": "item", "id": "pin",
                      "label": ("📌 Открепить" if c.get("pinned") else "📌 Закрепить")})
        if c.get("kind") != "saved":
            items.append({"type": "item", "id": "mute",
                          "label": ("🔔 Включить уведомления" if c.get("muted") else "🔕 Выключить уведомления")})
        if not in_chat:
            if c.get("unread"):
                items.append({"type": "item", "id": "read", "label": "✅ Пометить прочитанным"})
            else:
                items.append({"type": "item", "id": "unread", "label": "🔵 Пометить непрочитанным"})
        items.append({"type": "sep"})
        items.append({"type": "item", "id": "clear", "label": "🧹 Очистить историю"})
        items.append({"type": "item", "id": "delete", "label": "🗑 Удалить чат"})

        def handler(d):
            k = d.get("id")
            if k == "search":
                self.page().runJavaScript("openSearch()")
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
            elif k == "read":
                self._set_unread(cid, False)
            elif k == "unread":
                self._set_unread(cid, True)
            elif k == "clear":
                self._clear_history(cid)
            elif k == "delete":
                self.delete_chat(cid)
        self.show_context_menu(items, x, y, handler)

    # ============ сообщения: действия ============

    def show_msg_menu(self, mid, selection="", x=400, y=300):
        c = self.chats.get(self.current)
        m = self._find_msg(self.current, mid)
        if not m or m.get("kind") == "sys":
            return
        cid = self.current
        is_secret = c.get("kind") == "secret"
        items = [{"type": "reactions", "reactions": REACTIONS}]
        items.append({"type": "item", "id": "reply", "label": "↩ Ответить"})
        if m["kind"] == "out" and m.get("text") and not m.get("forwarded"):
            items.append({"type": "item", "id": "edit", "label": "✏ Изменить"})
        items.append({"type": "item", "id": "pin",
                      "label": "📌 Открепить" if c.get("pinned_msg") == mid else "📌 Закрепить"})
        items.append({"type": "sep"})
        if selection.strip():
            items.append({"type": "item", "id": "copy_sel", "label": "📋 Копировать выделенное"})
        if m.get("text"):
            items.append({"type": "item", "id": "copy", "label": "📋 Копировать текст"})
        if m.get("file"):
            items.append({"type": "item", "id": "open_file", "label": "📂 Открыть файл"})
            if not is_secret:
                items.append({"type": "item", "id": "save_file", "label": "💾 Сохранить как…"})
        if not is_secret:
            items.append({"type": "item", "id": "forward", "label": "➡ Переслать…"})
        if m.get("status") == "error":
            items.append({"type": "item", "id": "retry", "label": "🔄 Отправить повторно"})
        items.append({"type": "sep"})
        items.append({"type": "item", "id": "delete", "label": "🗑 Удалить"})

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
        if not self._can_send_to(cid):
            self.page().runJavaScript(
                "document.getElementById('inp').value=%s;"
                "document.getElementById('inp').dispatchEvent(new Event('input'));"
                % json.dumps(text))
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
        online = self.net_mode or self.ble_mode
        if c.get("kind") == "saved":
            msg["status"] = "read"
        else:
            msg["status"] = "sending" if online else "error"
        c["messages"].append(msg)
        c["last_ts"] = datetime.datetime.now().timestamp()
        c["last_read_id"] = msg["id"]
        if c.get("kind") != "saved" and online:
            self._deliver(cid, msg)

    def attach_paths(self, paths):
        cid = self.current
        if not cid or cid not in self.chats:
            self.show_info("Файлы", "Сначала откройте чат.")
            return
        if not self._can_send_to(cid):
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
            except OSError as e:
                self.show_info("Файлы", f"Не удалось скопировать {name}: {e}")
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
        if c.get("kind") == "group" and c.get("only_admins_pin"):
            if c.get("owner") != self.network_id and self.network_id not in c.get("admins", []):
                self.show_info("Группа", "Только администраторы могут закреплять сообщения.")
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
            self.show_info("Файл", "Файл не найден на диске.")
            return
        dest, _ = QFileDialog.getSaveFileName(self, "Сохранить как", f.get("name", "file"))
        if dest:
            try:
                shutil.copy2(f["path"], dest)
            except OSError as e:
                self.show_info("Файл", str(e))

    def _forward_message(self, mid):
        src = self.chats.get(self.current)
        if src and src.get("kind") == "secret":
            self.show_info("Секретный чат", "Пересылка сообщений из секретного чата запрещена.")
            return
        m = self._find_msg(self.current, mid)
        if not m:
            return
        targets = sorted(
            [(cid, c) for cid, c in self.chats.items() if c.get("kind") != "secret"],
            key=lambda kv: (kv[1].get("kind") != "saved", kv[1]["name"].lower())
        )
        items = []
        for cid, c in targets:
            icon = "🔖 " if c.get("kind") == "saved" else ("👥 " if c.get("kind") == "group" else "👤 ")
            items.append({"type": "item", "id": cid, "label": icon + c["name"]})
        author = m.get("forwarded_from") or (self.display_name if m["kind"] == "out"
                                             else m.get("sender") or src["name"])

        def handler(d):
            tcid = d.get("id")
            if not tcid or tcid not in self.chats:
                return
            if not self._can_send_to(tcid):
                return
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
        if not self._can_send_to(cid):
            return
        m["status"] = "sending"
        m.pop("via", None)
        self._deliver(cid, m)
        self.refresh()

    # ============ входящие ============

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
            if c.get("kind") == "secret":
                body = "Новое сообщение в секретном чате"
            else:
                body = text[:200] if self.notify_preview else "Новое сообщение"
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

    # ============ сеть ============

    def _server_url(self, path):
        a = self.server_addr.strip().rstrip("/") or DEFAULT_SERVER
        if "://" not in a:
            a = "http://" + a
        parts = urllib.parse.urlsplit(a)
        if parts.port is None:
            a = f"{parts.scheme}://{parts.hostname or 'localhost'}:8765"
        return a + path

    def _set_net_ok(self, ok):
        if ok != self._net_ok:
            self._net_ok = ok
            self._update_title()

    def _post(self, obj, done):
        req = QNetworkRequest(QUrl(self._server_url("/send")))
        req.setHeader(QNetworkRequest.ContentTypeHeader, "application/json")
        if hasattr(req, "setTransferTimeout"):
            req.setTransferTimeout(10000)
        reply = self.nam.post(req, QByteArray(json.dumps(obj, ensure_ascii=False).encode("utf-8")))

        def finished():
            ok = reply.error() == QNetworkReply.NoError
            if not ok:
                print("[net] send failed:", reply.errorString())
            reply.deleteLater()
            done(ok)
        reply.finished.connect(finished)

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
            else:
                sk = self._secret_key_bytes(c)
                base["e2e_text"] = e2e_encrypt(sk, text) if text else ""
                base["text"] = ""
        else:
            base["text"] = text

        f = msg.get("file")
        if f and os.path.isfile(f.get("path", "")) and os.path.getsize(f["path"]) <= max_file:
            with open(f["path"], "rb") as fh:
                raw_b64 = base64.b64encode(fh.read()).decode("ascii")
            if is_secret:
                sk = self._secret_key_bytes(c)
                base["e2e_file"] = e2e_encrypt(sk, raw_b64)
            else:
                base["file_data"] = raw_b64
            base["file_name"] = f["name"]
        elif f:
            lim = f"{max_file // 1024} КБ" if max_file < 1024 * 1024 else f"{max_file // (1024 * 1024)} МБ"
            note = f"📎 {f.get('name')} (файл больше {lim})"
            if is_secret:
                sk = self._secret_key_bytes(c)
                base["e2e_text"] = e2e_encrypt(sk, (text + "\n" if text else "") + note)
            else:
                base["text"] = (base["text"] + "\n" if base["text"] else "") + note
        return base

    def _deliver(self, cid, msg, control_ttl=None):
        c = self.chats.get(cid)
        if not c or c.get("kind") == "saved":
            return
        extra = {}
        if c.get("kind") == "group":
            targets = [x for x in c.get("members", []) if x != self.network_id]
            extra = {
                "group": c["name"],
                "members": targets + [self.network_id],
                "admins": c.get("admins", []),
                "owner": c.get("owner") or self.network_id,
                "description": c.get("description", ""),
            }
        else:
            targets = [c["name"]]
        if not targets:
            msg["status"] = "sent"
            return
        state = {"left": len(targets), "ok": True, "via": set()}
        mid = msg["id"]
        cache = {}

        def payload(limit):
            if limit not in cache:
                cache[limit] = dict(self._payload(c, msg, limit, control_ttl=control_ttl), **extra)
            return cache[limit]

        def done(ok, via=""):
            state["left"] -= 1
            state["ok"] = state["ok"] and ok
            if ok and via:
                state["via"].add(via)
            if state["left"]:
                return
            m = self._find_msg(cid, mid)
            if m and m.get("status") == "sending":
                m["status"] = "sent" if state["ok"] else "error"
                if state["ok"] and state["via"] == {"ble"}:
                    m["via"] = "ble"
            self.save_data()
            self.refresh()

        for t in targets:
            self._deliver_one(t, payload, done)

    def _deliver_one(self, target, payload, done):
        def via_server():
            if not self.net_mode:
                done(False)
                return

            def posted(ok):
                self._set_net_ok(ok)
                done(ok, "net")
            self._post(dict(payload(MAX_NET_FILE), to=target), posted)

        addr = self._ble_addr_for(target) if self.ble_mode else None
        if not addr:
            via_server()
            return

        def ble_sent(ok):
            if ok:
                done(True, "ble")
            else:
                via_server()
        self._ble_send(addr, dict(payload(MAX_BLE_FILE), to=target), ble_sent)

    def poll_network(self):
        if not self.net_mode or self._poll_reply is not None or self.network_id in ("", "Я"):
            return
        url = QUrl(self._server_url("/updates?to=" + urllib.parse.quote(self.network_id)))
        req = QNetworkRequest(url)
        if hasattr(req, "setTransferTimeout"):
            req.setTransferTimeout(8000)
        self._poll_reply = self.nam.get(req)
        self._poll_reply.finished.connect(self._on_poll)

    def _on_poll(self):
        reply, self._poll_reply = self._poll_reply, None
        if reply is None:
            return
        try:
            if reply.error() != QNetworkReply.NoError:
                self._set_net_ok(False)
                return
            self._set_net_ok(True)
            try:
                data = json.loads(bytes(reply.readAll()).decode("utf-8") or "{}")
            except (ValueError, UnicodeDecodeError):
                return
        finally:
            reply.deleteLater()
        got = False
        for m in (data.get("messages", []) if isinstance(data, dict) else []):
            got = self._on_net_message(m) or got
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

        is_secret = bool(m.get("secret"))
        group = m.get("group")

        if group:
            group = str(group)
            cid = self.find_by_name(group, "group")
            if not cid:
                if self.priv_groups == "contacts" and not self.find_by_name(sender, "chat"):
                    return False
                members = [x for x in m.get("members", []) if isinstance(x, str) and x != self.network_id]
                cid = self.create_chat(group, members=members or [sender])
                if m.get("owner"):
                    self.chats[cid]["owner"] = str(m["owner"])
                if isinstance(m.get("admins"), list):
                    self.chats[cid]["admins"] = [str(x) for x in m["admins"]]
                if m.get("description"):
                    self.chats[cid]["description"] = str(m["description"])
        elif is_secret:
            if sender == self.network_id:
                return False
            cid = self.find_by_name(sender, "secret")
            if not cid:
                cid = self.create_chat(sender, kind="secret")
                self._add_sys_msg(cid, "🔒 Собеседник начал секретный чат.")
            c = self.chats[cid]
            if m.get("dh_pub"):
                self._complete_secret_dh(c, str(m["dh_pub"]))
            if "control_ttl" in m:
                sec = int(m.get("control_ttl") or 0)
                c["ttl"] = sec
                txt = "⏱ Собеседник выключил таймер самоуничтожения." if sec == 0 else f"⏱ Собеседник установил таймер: {fmt_ttl(sec)}."
                self._add_sys_msg(cid, txt)
                return True
        else:
            if sender == self.network_id:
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
            except Exception as e:  # noqa: BLE001
                print("[net] file save failed:", e)

        if not text and not file:
            return False
        self._receive(cid, text, sender=sender if group else "", file=file,
                      quote=str(m.get("quote") or ""), quote_author=str(m.get("quote_author") or ""),
                      forwarded_from=str(m.get("forwarded_from") or ""), do_refresh=False, via=via)
        return True

    # ============ Bluetooth LE ============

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
            self.show_info("Bluetooth", (
                "Не найдены библиотеки для Bluetooth LE.\n\n"
                "Установите:  pip install bleak bless\n\n"
                f"Ошибка: {BLE_IMPORT_ERROR}"))
            self.refresh()
            return False
        self.ble = BleTransport(self.network_id, self)
        self.ble.received.connect(self._on_ble_received)
        self.ble.peers_changed.connect(self._on_ble_peers)
        self.ble.send_done.connect(self._on_ble_sent)
        self.ble.state_changed.connect(self._on_ble_state)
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

        def on():
            self.ble_mode = True
            if self._ble_start():
                self.save_data()
            self.refresh()
        self._with_name("Bluetooth", on)

    def _ble_send(self, addr, obj, callback):
        if not self.ble:
            callback(False)
            return
        token = uuid.uuid4().hex
        self._ble_cbs[token] = callback
        data = zlib.compress(json.dumps(obj, ensure_ascii=False).encode("utf-8"), 6)
        self.ble.send(addr, data, token)

    def _on_ble_sent(self, token, ok):
        cb = self._ble_cbs.pop(token, None)
        if cb:
            cb(ok)

    def _on_ble_state(self, state, text):
        if state == "error" and self.ble_mode:
            self.show_info("Bluetooth", text + (
                "\n\nПроверьте, что Bluetooth включён и адаптер поддерживает BLE."))

    def _on_ble_peers(self, payload):
        try:
            lst = json.loads(payload)
        except ValueError:
            return
        self.ble_peers = {p["addr"]: p for p in lst if isinstance(p, dict) and p.get("addr")}
        now = time.time()
        present = frozenset(p["hash"] for p in self.ble_peers.values() if now - p.get("seen", 0) < BLE_PEER_TTL)
        if present != self._ble_present:
            self._ble_present = present
            self.refresh()

    def _on_ble_received(self, text):
        try:
            m = json.loads(text)
        except ValueError:
            return
        if not isinstance(m, dict):
            return
        to = str(m.get("to") or "").strip().lstrip("@")
        if to and to != self.network_id:
            return
        sender = str(m.get("from") or "").strip().lstrip("@")
        if sender:
            self._ble_names[name_hash(sender).hex()] = sender
        if self._on_net_message(m, via="ble"):
            self.save_data()
            self.refresh()

    def act_ble_nearby(self, d):
        if not self.ble_mode:
            self.ask_confirm("Bluetooth выключен", "Включить Bluetooth, чтобы найти собеседников рядом?",
                             lambda ok: ok and self.act_toggle_ble({}), danger=False)
            return
        now = time.time()
        peers = sorted((p for p in self.ble_peers.values() if now - p.get("seen", 0) < BLE_PEER_TTL),
                       key=lambda p: -p.get("rssi", -999))
        if not peers:
            self.show_info("Рядом (Bluetooth)", (
                "Пока никого не найдено.\n\n"
                "У собеседника должен быть открыт этот мессенджер с включённым Bluetooth.\n"
                "Поиск идёт постоянно, первые соседи появляются через 5–15 секунд."))
            return
        known = {name_hash(c["name"]).hex(): c["name"] for c in self.chats.values() if c.get("kind") == "chat"}
        known.update(self._ble_names)
        items, names = [], {}
        for i, p in enumerate(peers):
            full = known.get(p["hash"])
            label = full or (p.get("short") or "?") + "…"
            items.append({"type": "item", "id": f"peer{i}",
                          "label": f"📡 {label}  ·  {p.get('rssi', '?')} dBm"})
            names[f"peer{i}"] = (full, p)

        def chosen(dd):
            sel = names.get(dd.get("id"))
            if not sel:
                return
            full, p = sel
            if full:
                self.open_chat(self.create_chat(full))
                return

            def named(name):
                name = (name or "").strip().lstrip("@")
                if not name:
                    return
                if name_hash(name).hex() != p["hash"]:
                    self.show_info("Bluetooth", f"Логин «{name}» не совпадает с этим устройством.")
                    return
                self.open_chat(self.create_chat(name))
            self.ask_text("Новый чат по Bluetooth",
                          "Логин виден не полностью. Введите точный @username собеседника:",
                          p.get("short") or "", named)
        self.show_context_menu(items, d.get("x", 60), d.get("y", 120), chosen)


class MainWindow(QMainWindow):
    def __init__(self):
        super().__init__()
        self.resize(1150, 720)
        self.setMinimumSize(380, 500)
        self.view = Messenger(self)
        self.setCentralWidget(self.view)
        self.setWindowIcon(self.view.app_icon)
        self.view._update_title()

    def closeEvent(self, e):
        self.view.save_data()
        self.view._ble_stop()
        if self.view.tray:
            self.view.tray.hide()
        e.accept()


def main():
    QApplication.setAttribute(Qt.AA_EnableHighDpiScaling, True)
    QApplication.setAttribute(Qt.AA_UseHighDpiPixmaps, True)
    app = QApplication(sys.argv)
    app.setApplicationName("Мессенджер")
    win = MainWindow()
    win.show()
    sys.exit(app.exec_())


if __name__ == "__main__":
    main()
