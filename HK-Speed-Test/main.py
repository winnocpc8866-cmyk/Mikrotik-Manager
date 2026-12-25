#!/usr/bin/env python3
"""HK Speed Test - Android/Kivy edition."""
import math
import socket
import threading
import time
import json
import os
import urllib.request
from datetime import datetime

from kivy.app import App
from kivy.clock import Clock
from kivy.core.window import Window
from kivy.graphics import Color, Line, RoundedRectangle
from kivy.metrics import dp
from kivy.uix.boxlayout import BoxLayout
from kivy.uix.button import Button
from kivy.uix.gridlayout import GridLayout
from kivy.uix.label import Label
from kivy.uix.progressbar import ProgressBar
from kivy.uix.spinner import Spinner
from kivy.uix.widget import Widget

SERVERS = {
    "Hong Kong": "speedtest.hkg12.hk.leaseweb.net",
    "Singapore": "speedtest.sin1.sg.leaseweb.net",
    "Tokyo": "speedtest.tyo11.jp.leaseweb.net",
}
DURATION, THREADS = 10, 6
BG, CARD, TXT, MUTED = (0.043, 0.063, 0.125, 1), (0.086, 0.114, 0.208, 1), (0.945, 0.961, 0.98, 1), (0.55, 0.60, 0.72, 1)
CYAN, PURPLE, RED = (0.13, 0.82, 0.93, 1), (0.65, 0.53, 0.98, 1), (0.98, 0.44, 0.52, 1)


def rating(mbps):
    if mbps >= 50:
        return "Excellent ★★★★"
    if mbps >= 20:
        return "Good ★★★"
    if mbps >= 5:
        return "Fair ★★"
    return "Slow ★"


class MetricCard(BoxLayout):
    def __init__(self, title, color, **kwargs):
        super().__init__(orientation="vertical", padding=dp(8), spacing=dp(5), **kwargs)
        with self.canvas.before:
            Color(*CARD)
            self.bg = RoundedRectangle(radius=[dp(14)])
        self.bind(pos=self._paint, size=self._paint)
        self.add_widget(Label(text=title, color=MUTED, font_size="12sp"))
        self.value = Label(text="--", color=color, bold=True, font_size="22sp")
        self.add_widget(self.value)

    def _paint(self, *_):
        self.bg.pos, self.bg.size = self.pos, self.size


class SpeedGraph(Widget):
    def __init__(self, **kwargs):
        super().__init__(**kwargs)
        self.values = []
        self.bind(pos=self.draw, size=self.draw)

    def set_values(self, values):
        self.values = list(values)
        self.draw()

    def draw(self, *_):
        self.canvas.clear()
        with self.canvas:
            Color(*CARD)
            RoundedRectangle(pos=self.pos, size=self.size, radius=[dp(14)])
            if len(self.values) > 1:
                Color(*CYAN)
                peak = max(self.values) or 1
                pts = []
                for i, value in enumerate(self.values):
                    x = self.x + dp(12) + (self.width - dp(24)) * i / max(1, len(self.values)-1)
                    y = self.y + dp(12) + (self.height - dp(24)) * value / peak
                    pts.extend([x, y])
                Line(points=pts, width=dp(2.2), cap="round", joint="round")


class SpeedTestApp(App):
    def build(self):
        Window.clearcolor = BG
        self.title = "HK Speed Test"
        self.server = "Hong Kong"
        self.running = False
        self.stop_event = threading.Event()
        self.lock = threading.Lock()
        self.total = 0
        self.speed = self.peak = 0.0
        self.ping = self.jitter = None
        self.progress = 0.0
        self.history = []
        self.samples = []
        self.log = self.load_log()

        root = BoxLayout(orientation="vertical", padding=[dp(16), dp(12)], spacing=dp(10))
        header = Label(text="[b]⚡ HK SPEED TEST[/b]", markup=True, font_size="23sp",
                       color=TXT, size_hint_y=None, height=dp(42))
        root.add_widget(header)

        self.server_picker = Spinner(text=self.server, values=list(SERVERS), size_hint_y=None,
                                     height=dp(44), background_normal="", background_color=CARD,
                                     color=CYAN, font_size="15sp")
        self.server_picker.bind(text=self.change_server)
        root.add_widget(self.server_picker)

        gauge = BoxLayout(orientation="vertical", size_hint_y=0.34, spacing=dp(2))
        self.speed_label = Label(text="0.00", color=TXT, bold=True, font_size="48sp")
        gauge.add_widget(self.speed_label)
        gauge.add_widget(Label(text="Mbps", color=CYAN, font_size="17sp", size_hint_y=None, height=dp(25)))
        self.status_label = Label(text="Tap START to begin", color=MUTED, font_size="13sp")
        gauge.add_widget(self.status_label)
        root.add_widget(gauge)

        cards = GridLayout(cols=3, spacing=dp(8), size_hint_y=None, height=dp(92))
        self.ping_card = MetricCard("PING ms", PURPLE)
        self.jitter_card = MetricCard("JITTER ms", RED)
        self.peak_card = MetricCard("PEAK Mbps", CYAN)
        for card in (self.ping_card, self.jitter_card, self.peak_card):
            cards.add_widget(card)
        root.add_widget(cards)

        graph_title = Label(text="LIVE DOWNLOAD", color=MUTED, font_size="11sp",
                            size_hint_y=None, height=dp(22), halign="left")
        graph_title.bind(size=lambda inst, val: setattr(inst, "text_size", val))
        root.add_widget(graph_title)
        self.graph = SpeedGraph(size_hint_y=0.20)
        root.add_widget(self.graph)

        self.data_label = Label(text="Data used: 0.0 MB", color=MUTED, font_size="12sp",
                                size_hint_y=None, height=dp(24))
        root.add_widget(self.data_label)
        self.progress_bar = ProgressBar(max=100, value=0, size_hint_y=None, height=dp(6))
        root.add_widget(self.progress_bar)

        self.start_button = Button(text="▶  START", size_hint_y=None, height=dp(52),
                                   background_normal="", background_color=CYAN, color=BG,
                                   bold=True, font_size="17sp")
        self.start_button.bind(on_release=self.start_test)
        root.add_widget(self.start_button)

        root.add_widget(Label(text="[b]RECENT TESTS[/b]", markup=True, color=MUTED,
                              font_size="12sp", size_hint_y=None, height=dp(22)))
        self.history_label = Label(text=self.history_text(), color=MUTED, font_size="11sp",
                                   halign="left", valign="top")
        self.history_label.bind(size=lambda inst, val: setattr(inst, "text_size", val))
        root.add_widget(self.history_label)
        return root

    def change_server(self, _spinner, value):
        if not self.running:
            self.server = value

    def load_log(self):
        try:
            path = os.path.join(self.user_data_dir, "speed_history.json")
            with open(path, encoding="utf-8") as handle:
                return json.load(handle)[-3:]
        except (OSError, ValueError):
            return []

    def history_text(self):
        if not self.log:
            return "No tests yet"
        return "\n".join("{} • {} • {} ms • {} Mbps".format(
            row.get("time", ""), row.get("server", ""), row.get("ping", "--"),
            row.get("mbps", 0)) for row in reversed(self.log))

    def start_test(self, *_):
        if self.running:
            self.stop_event.set()
            self.status_label.text = "Stopping test..."
            return
        self.running = True
        self.stop_event.clear()
        self.total, self.speed, self.peak, self.progress = 0, 0.0, 0.0, 0.0
        self.ping = self.jitter = None
        self.history, self.samples = [], []
        self.speed_label.text = "0.00"
        self.ping_card.value.text = "--"
        self.jitter_card.value.text = "--"
        self.peak_card.value.text = "0.0"
        self.progress_bar.value = 0
        self.data_label.text = "Data used: 0.0 MB"
        self.server_picker.disabled = True
        self.start_button.text = "■  STOP"
        self.start_button.background_color = RED
        self.status_label.text = "Connecting to server..."
        threading.Thread(target=self.run_test, daemon=True).start()
        Clock.schedule_interval(self.refresh, 0.25)

    def run_test(self):
        host = SERVERS[self.server]
        times = []
        for _ in range(6):
            if self.stop_event.is_set():
                break
            try:
                started = time.perf_counter()
                with socket.create_connection((host, 80), timeout=4):
                    times.append((time.perf_counter() - started) * 1000)
            except OSError:
                pass
        if not times:
            self.finish("Could not connect to server")
            return
        self.ping = min(times)
        if len(times) > 1:
            self.jitter = sum(abs(a-b) for a, b in zip(times, times[1:])) / (len(times)-1)
        Clock.schedule_once(lambda _dt: setattr(self.status_label, "text", "Downloading..."))

        url = "http://{}/100mb.bin".format(host)
        start = time.monotonic()
        deadline = start + DURATION

        def worker():
            while time.monotonic() < deadline and not self.stop_event.is_set():
                try:
                    req = urllib.request.Request(url, headers={"User-Agent": "HK-Speed-Test/1.0"})
                    with urllib.request.urlopen(req, timeout=6) as response:
                        while time.monotonic() < deadline and not self.stop_event.is_set():
                            chunk = response.read(65536)
                            if not chunk:
                                break
                            with self.lock:
                                self.total += len(chunk)
                except Exception:
                    time.sleep(0.35)

        workers = [threading.Thread(target=worker, daemon=True) for _ in range(THREADS)]
        for thread in workers:
            thread.start()

        samples = [(start, 0)]
        while time.monotonic() < deadline and not self.stop_event.is_set():
            time.sleep(0.25)
            now = time.monotonic()
            with self.lock:
                total = self.total
            samples = (samples + [(now, total)])[-5:]
            if len(samples) > 1:
                t0, b0 = samples[0]
                t1, b1 = samples[-1]
                self.speed = (b1-b0) * 8 / max(0.001, t1-t0) / 1_000_000
                self.peak = max(self.peak, self.speed)
            self.progress = min(1.0, (now-start)/DURATION)
            self.history.append(self.speed)
        self.stop_event.set()
        for thread in workers:
            thread.join(timeout=1)
        elapsed = max(0.1, time.monotonic()-start)
        with self.lock:
            total = self.total
        self.speed = total * 8 / elapsed / 1_000_000
        if total:
            self.finish("{} • {:.2f} MB/s • {}".format("Average", self.speed/8, rating(self.speed)), True)
        else:
            self.finish("Download failed or no data received")

    def finish(self, message, success=False):
        self.running = False
        if success:
            self.log.append({"time": datetime.now().strftime("%d-%m %H:%M"),
                             "server": self.server, "ping": round(self.ping or 0),
                             "mbps": round(self.speed, 2)})
            self.log = self.log[-3:]
            try:
                os.makedirs(self.user_data_dir, exist_ok=True)
                with open(os.path.join(self.user_data_dir, "speed_history.json"), "w", encoding="utf-8") as handle:
                    json.dump(self.log, handle)
            except OSError:
                pass
        Clock.schedule_once(lambda _dt: self.finish_ui(message))

    def finish_ui(self, message):
        self.status_label.text = message
        self.start_button.text = "▶  START"
        self.start_button.background_color = CYAN
        self.server_picker.disabled = False
        self.server_picker.disabled = False
        self.history_label.text = self.history_text()
        self.progress_bar.value = 100 if self.total else self.progress_bar.value

    def refresh(self, _dt):
        self.speed_label.text = "{:.2f}".format(self.speed)
        self.ping_card.value.text = "--" if self.ping is None else "{:.0f}".format(self.ping)
        self.jitter_card.value.text = "--" if self.jitter is None else "{:.0f}".format(self.jitter)
        self.peak_card.value.text = "{:.1f}".format(self.peak)
        with self.lock:
            total = self.total
        self.data_label.text = "Data used: {:.1f} MB".format(total/1_000_000)
        self.progress_bar.value = self.progress * 100
        self.graph.set_values(self.history[-40:])
        if not self.running:
            return False
        return True


if __name__ == "__main__":
    SpeedTestApp().run()
