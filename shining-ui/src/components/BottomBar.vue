<template>
  <div
      class="bottom-bar"
      :class="{ expanded: showLyrics, resizing: isResizingLyrics }"
      :style="bottomBarStyle"
  >
    <div ref="audioHost" class="audio-host" aria-hidden="true"></div>
    <div v-if="isMobileAndroid" class="offline-tools">
      <div class="playback-mode-switch" role="group" aria-label="播放模式">
        <button type="button" :class="{ active: !offlineMode }" :disabled="!offlineMode" @click="switchToOnline">在线</button>
        <button type="button" :class="{ active: offlineMode }" :disabled="offlineMode" @click="switchToOffline">离线</button>
      </div>
    </div>
    <div class="fixed-bar">
      <div class="song-info">
        <button
            type="button"
            class="current-song-link"
            :disabled="offlineMode || !currentSong || !currentSong.id"
            :title="currentSong && currentSong.id ? '查看歌曲详情' : ''"
            @click="goToSongDetail(currentSong.id)"
        >
          <img :src="currentSong.coverUrl || defaultCover" class="song-cover" alt="歌曲封面" />
          <span class="song-details">
            <span>{{ currentSong.title || '未知歌曲' }}</span>
            <span class="artist">歌手：{{ getArtistName(currentSong.artistId) }}</span>
          </span>
        </button>
        <button
            class="favorite-btn"
            :class="{ active: currentSong && currentSong.favorite }"
            @click.stop="toggleFavoriteFromPlayer"
            :disabled="offlineMode"
            :title="currentSong && currentSong.favorite ? '取消收藏' : '收藏歌曲'"
        >
          <span class="heart-icon"></span>
        </button>
        <button
            class="player-share-btn"
            type="button"
            title="分享"
            :disabled="offlineMode || !currentSong || !currentSong.id"
            @click.stop="openSongShare"
        >
          ↗
        </button>
      </div>

      <div class="player-controls">
        <div class="progress-bar">
          <span>{{ formatTime(currentTime) }}</span>
          <input
              type="range"
              v-model="currentTime"
              :max="duration"
              @input="seek"
              class="progress-slider"
          />
          <span>{{ formatTime(duration) }}</span>
        </div>

        <div class="control-buttons">
          <button class="icon-btn" @click="playPrev" :disabled="!hasPrev">
            <span class="icon prev"></span>
          </button>
          <button
              class="icon-btn play-btn"
              @click="togglePlay"
              :disabled="!selectingSong && !audio.src && !(currentSong && currentSong.fileUrl)"
          >
            <span class="icon" :class="isPlaying ? 'pause' : 'play'"></span>
          </button>
          <button class="icon-btn" @click="playNext" :disabled="!hasNext">
            <span class="icon next"></span>
          </button>

          <!-- 播放模式下拉 -->
          <div class="mode-dropdown">
            <button class="mode-btn" @click="cyclePlayMode" :title="playModeLabel">
              <span class="mode-current">{{ playModeLabel }}</span>
              <span class="mode-arrow"></span>
            </button>
            <transition name="fade">
              <div v-if="showPlayModeMenu" class="mode-menu">
                <div
                    class="mode-menu-item"
                    :class="{ active: playMode === 'sequential' }"
                    @click="setPlayMode('sequential')"
                >
                  <div class="mode-menu-label">列表循环</div>
                  <div class="mode-menu-desc">按顺序播放并循环整个列表</div>
                </div>
                <div
                    class="mode-menu-item"
                    :class="{ active: playMode === 'shuffle' }"
                    @click="setPlayMode('shuffle')"
                >
                  <div class="mode-menu-label">随机播放</div>
                  <div class="mode-menu-desc">从列表中随机选择下一首</div>
                </div>
                <div
                    class="mode-menu-item"
                    :class="{ active: playMode === 'single' }"
                    @click="setPlayMode('single')"
                >
                  <div class="mode-menu-label">单曲循环</div>
                  <div class="mode-menu-desc">当前歌曲循环播放</div>
                </div>
                <div
                    class="mode-menu-item"
                    :class="{ active: playMode === 'stop' }"
                    @click="setPlayMode('stop')"
                >
                  <div class="mode-menu-label">播完停止</div>
                  <div class="mode-menu-desc">当前歌曲结束后停止播放</div>
                </div>
              </div>
            </transition>
          </div>

        </div>
      </div>

      <div class="volume-area">
        <div
            class="volume-control"
            @mouseenter="showVolumePanel = true"
            @mouseleave="hideVolumePanel"
            @focusin="showVolumePanel = true"
            @focusout="hideVolumePanel"
        >
          <button
              type="button"
              class="icon-btn volume-btn"
              :title="volume === 0 ? '取消静音' : '静音'"
              :aria-label="volume === 0 ? '取消静音' : '静音'"
              @click="toggleMute"
          >
            <span class="icon" :class="volumeIconClass"></span>
          </button>
          <transition name="volume-fade">
            <div
                v-if="showVolumePanel"
                class="volume-panel"
                :style="{ '--volume-percent': volumePercent + '%' }"
            >
              <span class="volume-value">{{ volumePercent }}%</span>
              <input
                  type="range"
                  class="volume-slider"
                  min="0"
                  max="1"
                  step="0.01"
                  :value="volume"
                  aria-label="音量"
                  @input="setVolume($event.target.value)"
              />
            </div>
          </transition>
        </div>
      </div>

      <div class="player-tools">
        <button class="toggle-lyrics" :class="{ open: showLyrics }" @click="toggleLyrics">
          {{ showLyrics ? '收起歌词' : '展开歌词' }}
        </button>
      </div>
    </div>

    <div
        class="lyrics-panel"
        :class="{ 'mobile-lyrics-panel': isMobileAndroid }"
        v-if="showLyrics"
        :style="{ height: lyricsPanelHeight + 'px' }"
    >
      <!-- 顶部拖拽区域 -->
      <div class="lyrics-resize-handle" @mousedown="startLyricsResize"></div>

      <div v-if="isMobileAndroid" class="mobile-lyrics-tabs">
        <button type="button" :class="{ active: mobileLyricsTab === 'lyrics' }" @click="mobileLyricsTab = 'lyrics'">歌词</button>
        <button type="button" :class="{ active: mobileLyricsTab === 'playlist' }" @click="mobileLyricsTab = 'playlist'">播放列表</button>
      </div>
      <div class="panel-content">
        <div class="playlist-panel" :class="{ 'mobile-hidden': isMobileAndroid && mobileLyricsTab !== 'playlist' }">
          <div class="playlist-header">
            <div class="title">当前播放列表</div>
            <div class="playlist-header-right">
              <div class="subtitle" v-if="userId || offlineMode">
                共 {{ offlineMode ? offlineQueueSongs.length : currentPlaylistSongs.length }} 首
              </div>
              <div class="subtitle" v-else>登录后自动保存播放记录</div>
              <button
                  v-if="(offlineMode && offlineQueue.length) || (!offlineMode && userId && currentPlaylistSongs.length > 0)"
                  class="clear-playlist-btn"
                  @click="clearPlaylist"
              >
                清空列表
              </button>
            </div>
          </div>
          <div v-if="(offlineMode && offlineQueue.length) || (!offlineMode && userId && currentPlaylistSongs.length)" class="playlist-list">
            <div
                v-for="(song, idx) in offlineMode ? offlineQueueSongs : currentPlaylistSongs"
                :key="song.id || idx"
                :class="['playlist-item', { active: currentSong && song.id === currentSong.id }]"
                @click="playFromCurrentList(idx)"
            >
              <div class="order">{{ idx + 1 }}</div>
              <div class="info">
                <button
                    type="button"
                    class="name song-name-link"
                    :title="song.title || '未知歌曲'"
                    @click.stop="offlineMode ? playOfflineSong(song.id) : goToSongDetail(song.id)"
                >
                  {{ song.title || '未知歌曲' }}
                </button>
                <p class="artist">歌手：{{ getArtistName(song.artistId) }}</p>
              </div>
              <button
                  class="remove-btn"
                  @click.stop="offlineMode ? removeOfflineQueue(song.id) : removeSongFromPlaylist(song.id)"
                  :disabled="!offlineMode && !currentPlaylistId"
              >
                移除
              </button>
            </div>
          </div>
          <p v-else-if="offlineMode" class="playlist-empty">播放任意歌曲后会自动加入此处～</p>
          <p v-else-if="userId" class="playlist-empty">播放任意歌曲后会自动加入此处～</p>
          <p v-else class="playlist-empty">登录账号后可同步播放列表</p>
        </div>
        <div class="lyrics-right" :class="{ 'mobile-hidden': isMobileAndroid && mobileLyricsTab !== 'lyrics' }">
          <div class="lyric-header">
            <div class="title">歌词</div>
            <div class="controls">
              <div class="lyrics-select" v-if="allLyrics.length > 1 && !bilingualMode">
                <select v-model="selectedLyricId" @change="loadSelectedLyrics">
                  <option v-for="lyric in allLyrics" :key="lyric.id" :value="lyric.id">
                    {{ lyricLabel(lyric.languageMsg) }} #{{ lyric.id }}
                  </option>
                </select>
              </div>
              <div class="lang-select">
                <span class="lang-btn" :class="{ active: !bilingualMode && selectedLang === 'ja', disabled: !hasLang('ja') }" @click="hasLang('ja') && setSingleLang('ja')">日</span>
                <span class="lang-btn" :class="{ active: !bilingualMode && selectedLang === 'zh', disabled: !hasLang('zh') }" @click="hasLang('zh') && setSingleLang('zh')">中</span>
                <span class="lang-btn" :class="{ active: !bilingualMode && selectedLang === 'en', disabled: !hasLang('en') }" @click="hasLang('en') && setSingleLang('en')">英</span>
                <span class="lang-btn bilingual-btn" :class="{ active: bilingualMode }" @click="toggleBilingual">全</span>
              </div>
              <div class="color-select">
                <span class="color-btn pink" :class="{ active: highlightColor === 'pink' }" @click="setHighlightColor('pink')"></span>
                <span class="color-btn blue" :class="{ active: highlightColor === 'blue' }" @click="setHighlightColor('blue')"></span>
                <span class="color-btn green" :class="{ active: highlightColor === 'green' }" @click="setHighlightColor('green')"></span>
                <span class="color-btn purple" :class="{ active: highlightColor === 'purple' }" @click="setHighlightColor('purple')"></span>
              </div>
            </div>
          </div>
          <div
              class="lyrics-content"
              ref="lyricsContent"
              :class="[
              'highlight-color-' + highlightColor,
              { empty: !displayLyrics.length }
            ]"
          >
            <div v-for="(line, index) in displayLyrics" :key="index" class="lyrics-group">
              <div v-if="line.break" class="lyric-break"></div>
              <div v-else
                  :class="{ active: isActiveLine(line.time, index) }"
                  class="lyric-line"
                  ref="lyricLines"
              >
                <template v-if="bilingualMode">
                  <p v-for="(lang, li) in availableLangs" :key="li"
                     :class="li === 0 ? 'lyric-primary' : 'lyric-secondary'"
                     v-show="line[lang]">{{ line[lang] }}</p>
                  <p v-if="line.text" class="lyric-primary">{{ line.text }}</p>
                </template>
                <template v-else-if="line.text">
                  <p>{{ line.text }}</p>
                </template>
                <template v-else>
                  <p v-if="line[selectedLang]">{{ line[selectedLang] }}</p>
                  <p v-else-if="getFirstLang(line)">{{ getFirstLang(line) }}</p>
                </template>
              </div>
            </div>
            <p v-if="!displayLyrics.length" class="no-lyric">
              <span>暂无歌词</span>
            </p>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import { registerPlugin } from '@capacitor/core';
import musicApi from '@/api/music';
import statisticsApi from '@/api/statistics';
import defaultCover from '@/assets/default-cover.png';
import { isAndroidApp } from '@/utils/androidServer';
import { cachePlayedSong, getCachedSong, listCachedSongs, setNativeOfflineMode } from '@/offline/audioCacheService';
import {
  parseLyrics as parseLrc,
  timeToSeconds,
  mergeMultiLang,
  detectLangs,
  normalizeLyricLang,
  orderLyricLangs,
  lyricLangLabel,
} from '@/utils/lrcParser';
const systemMedia = isAndroidApp ? registerPlugin('SystemMedia') : null;

function detectMobileBrowser() {
  if (isAndroidApp || typeof navigator === 'undefined') return false;
  const ua = navigator.userAgent || '';
  if (/Android|iPhone|iPad|iPod|Mobile|HarmonyOS|MicroMessenger|QQ\//i.test(ua)) return true;
  return navigator.platform === 'MacIntel' && (navigator.maxTouchPoints || 0) > 1;
}

const isMobileBrowser = detectMobileBrowser();
const useNativeAudioOutput = isAndroidApp || isMobileBrowser;
const webMediaSessionSupported = !isAndroidApp && typeof navigator !== 'undefined' && 'mediaSession' in navigator;

function generatePlaySessionId() {
  if (typeof window !== 'undefined' && window.crypto?.randomUUID) {
    return window.crypto.randomUUID();
  }
  if (typeof window !== 'undefined' && window.crypto?.getRandomValues) {
    const bytes = new Uint8Array(16);
    window.crypto.getRandomValues(bytes);
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, ch => {
    const r = Math.random() * 16 | 0;
    const v = ch === 'x' ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

export default {
  name: 'BottomBar',
  watch: {
    playMode(mode) {
      // Let Android and mobile browsers repeat a track natively without a background JS/API round trip.
      if (useNativeAudioOutput) this.audio.loop = mode === 'single';
      this._pendingShuffleNextId = null;
      if (!this.offlineMode && this.isPlaying) {
        this.prefetchNextSong();
      }
    },
    currentSong: {
      deep: true,
      handler() {
        this.broadcastPlaybackState();
        this.syncSystemMediaState(true);
      },
    },
    currentTime() {
      this.broadcastPlaybackState();
      this.syncSystemMediaState();
    },
    isPlaying() {
      this.broadcastPlaybackState();
      this.syncSystemMediaState(true);
    },
    duration() {
      this.broadcastPlaybackState();
      this.syncSystemMediaState(true);
    },
  },
  data() {
    const audio = document.createElement('audio');
    audio.preload = 'auto';
    audio.playsInline = true;
    audio.setAttribute('playsinline', '');
    audio.setAttribute('webkit-playsinline', '');
    audio.setAttribute('x-webkit-airplay', 'allow');
    if (isAndroidApp) audio.crossOrigin = 'anonymous';
    return {
      currentSong: {},
      currentPlaySessionId: null,
      allLyrics: [],
      selectedLyricId: null,
      selectedLang: 'ja',
      bilingualMode: false,
      parsedLyrics: [],
      bilingualLyrics: [],
      availableLangs: [],
      audio,
      isPlaying: false,
      currentTime: 0,
      duration: 0,
      actualListenedTime: 0,
      lastKnownAudioTime: 0,
      showLyrics: false,
      isMobileAndroid: isAndroidApp && window.innerWidth <= 768,
      mobileLyricsTab: 'lyrics',
      defaultCover,
      highlightColor: 'pink',
      userId: null,
      offlineMode: false,
      offlineLibraryOpen: false,
      offlineCachedSongs: [],
      offlineQueue: [],
      offlineSongId: null,
      offlineError: '',
      networkOnline: navigator.onLine,
      selectingSong: false,
      playRequested: false,
      onlineSnapshot: null,
      currentPlaylistId: null,
      currentPlaylistSongs: [],
      playMode: 'sequential', // stop | sequential | single | shuffle
      playlist: [],
      currentIndex: -1,
      showPlayModeMenu: false,
      shuffleHistory: [],
      shuffleHistoryIndex: -1,

      // 歌词区域拖拽相关状态
      lyricsPanelHeight: 240,
      lyricsMinHeight: 130,
      lyricsMaxHeight: 520,
      isResizingLyrics: false,
      resizeStartY: 0,
      resizeStartHeight: 240,
      bottomFixedHeight: isAndroidApp && window.innerWidth <= 768 ? 136 : 104,
      artistNameCache: {},
      playSource: 'unknown',
      audioContext: null,
      gainNode: null,
      audioSourceConnected: false,
      volume: 1,
      lastNonZeroVolume: 1,
      showVolumePanel: false,
    };
  },
  computed: {
    hasPrev() {
      if (this.playMode === 'shuffle') {
        return this.playlist.length > 1;
      }
      return this.playlist.length > 0 && this.currentIndex > 0;
    },
    hasNext() {
      if (this.playMode === 'shuffle' || this.playMode === 'sequential') {
        return this.playlist.length > 0;
      }
      return (
          this.playlist.length > 0 &&
          this.currentIndex >= 0 &&
          this.currentIndex < this.playlist.length - 1
      );
    },
    playModeLabel() {
      if (this.playMode === 'single') return '单曲循环';
      if (this.playMode === 'sequential') return '列表循环';
      if (this.playMode === 'shuffle') return '随机播放';
      return '播完停止';
    },
    volumePercent() {
      return Math.round(this.volume * 100);
    },
    volumeIconClass() {
      if (this.volume <= 0) return 'volume-muted';
      if (this.volume < 0.5) return 'volume-low';
      return 'volume-high';
    },
    bottomBarStyle() {
      const base = this.bottomFixedHeight;
      const total = this.showLyrics ? base + this.lyricsPanelHeight : base;
      return {
        height: total + 'px'
      };
    },
    displayLyrics() {
      return this.bilingualMode ? this.bilingualLyrics : this.parsedLyrics;
    },
    offlineQueueSongs() {
      return this.offlineQueue
        .map(id => this.offlineCachedSongs.find(song => String(song.id) === id))
        .filter(Boolean);
    },
  },
  created() {
    this._systemMediaAlive = true;
    this._systemMediaActive = false;
    this._systemMediaLastSent = 0;
    this._systemMediaListener = null;
    if (systemMedia) {
      systemMedia.addListener('mediaCommand', this.handleSystemMediaCommand).then(listener => {
        if (this._systemMediaAlive) this._systemMediaListener = listener;
        else listener.remove();
      }).catch(error => console.warn('[SystemMedia] 监听注册失败:', error));
    }
    this._playSeq = 0;
    this._lastPlaylistLoadId = 0;
    this._modeSeq = 0;
    this._playlistSetByEvent = false;
    this._saveStateTimer = null;
    this._webMediaMetaKey = '';
    this._webMediaPosLastSent = 0;
    this._prefetchedSong = null;
    this._prefetchSeq = 0;
    this._pendingShuffleNextId = null;
    this.initWebMediaSession();
    let userBase = {};
    try { userBase = JSON.parse(localStorage.getItem('userBase') || '{}'); } catch (e) { /* ignore */ }
    this.userId = userBase.id ?? null;
    this.loadOfflineState();
    if (this.userId && !this.offlineMode) {
      this.loadCurrentPlaylist();
      this.restorePlaybackState();
    }
    if (this.offlineMode) {
      setNativeOfflineMode(true).then(() => this.restoreOfflineSelection()).catch(error => { this.offlineError = error.message; });
    } else if (isAndroidApp) {
      setNativeOfflineMode(false).catch(error => { this.offlineError = error.message; });
    }
    this.audio.addEventListener('timeupdate', this.updateProgress);
    this.audio.addEventListener('loadedmetadata', this.updateDuration);
    this.audio.addEventListener('ended', this.handleEnded);
    this.audio.addEventListener('play', this.syncAudioPlayState);
    this.audio.addEventListener('pause', this.syncAudioPlayState);
    this.audio.addEventListener('pause', this.saveOfflineOnPause);
    this.audio.addEventListener('seeked', this.onAudioSeeked);
    this.audio.addEventListener('error', this.syncAudioPlayState);
    this.$bus.on('playSong', this.handlePlaySongEvent);
    this.$bus.on('offlineLibrary:request', this.publishOfflineLibrary);
    this.$bus.on('offlineLibrary:command', this.handleOfflineLibraryCommand);
    this.$bus.on('refreshCurrentPlaylist', this.loadCurrentPlaylist);
    window.addEventListener('userBaseUpdated', this.handleUserStateChange);
    window.addEventListener('beforeunload', this.onBeforeUnload);
    window.addEventListener('online', this.refreshNetworkHint);
    window.addEventListener('offline', this.refreshNetworkHint);
    document.addEventListener('visibilitychange', this.handleVisibilityChange);
  },
  mounted() {
    if (this.$refs.audioHost && this.audio && !this.audio.parentNode) {
      this.$refs.audioHost.appendChild(this.audio);
    }
    this.audio.loop = useNativeAudioOutput && this.playMode === 'single';
  },
  beforeUnmount() {
    this._systemMediaAlive = false;
    if (this._systemMediaListener) this._systemMediaListener.remove();
    if (systemMedia) systemMedia.stop().catch(error => console.warn('[SystemMedia] 关闭失败:', error));
    this.clearWebMediaSession();
    this.reportPlayEnd('destroy');
    if (this.offlineMode) this.persistOfflineState();
    else this.savePlaybackStateNow();
    this.audio.removeEventListener('timeupdate', this.updateProgress);
    this.audio.removeEventListener('loadedmetadata', this.updateDuration);
    this.audio.removeEventListener('ended', this.handleEnded);
    this.audio.removeEventListener('play', this.syncAudioPlayState);
    this.audio.removeEventListener('pause', this.syncAudioPlayState);
    this.audio.removeEventListener('pause', this.saveOfflineOnPause);
    this.audio.removeEventListener('seeked', this.onAudioSeeked);
    this.audio.removeEventListener('error', this.syncAudioPlayState);
    this.$bus.off('playSong', this.handlePlaySongEvent);
    this.$bus.off('offlineLibrary:request', this.publishOfflineLibrary);
    this.$bus.off('offlineLibrary:command', this.handleOfflineLibraryCommand);
    this.$bus.off('refreshCurrentPlaylist', this.loadCurrentPlaylist);
    this.audio.pause();
    this.audio.src = '';
    if (this.audio.parentNode) {
      this.audio.parentNode.removeChild(this.audio);
    }
    if (this.audioContext) {
      this.audioContext.close().catch(() => {});
      this.audioContext = null;
    }
    window.removeEventListener('userBaseUpdated', this.handleUserStateChange);
    window.removeEventListener('mousemove', this.onLyricsResizing);
    window.removeEventListener('mouseup', this.stopLyricsResize);
    window.removeEventListener('beforeunload', this.onBeforeUnload);
    window.removeEventListener('online', this.refreshNetworkHint);
    window.removeEventListener('offline', this.refreshNetworkHint);
    document.removeEventListener('visibilitychange', this.handleVisibilityChange);
    if (this._saveStateTimer) clearTimeout(this._saveStateTimer);
  },
  methods: {
    handleSystemMediaCommand({ command, positionMs }) {
      if (!this._systemMediaAlive) return;
      if (command === 'play' && !this.isPlaying) this.togglePlay();
      else if (command === 'pause' && this.isPlaying) this.togglePlay();
      else if (command === 'next') this.playNext();
      else if (command === 'previous') this.playPrev();
      else if (command === 'seek' && this.audio.src && Number.isFinite(positionMs)) {
        this.currentTime = Math.max(0, Math.min(positionMs / 1000, this.audio.duration || 0));
        this.seek();
        this.syncSystemMediaState(true);
      }
    },
    syncSystemMediaState(force = false) {
      if (webMediaSessionSupported) {
        this.syncWebMediaSession(force);
      }
      if (!systemMedia || !this._systemMediaAlive) return;
      const song = this.currentSong;
      if (!song?.id || !this.audio.src) {
        if (!this.selectingSong && this._systemMediaActive) {
          this._systemMediaActive = false;
          systemMedia.stop().catch(error => console.warn('[SystemMedia] 关闭失败:', error));
        }
        return;
      }
      if (!this.isPlaying && !this._systemMediaActive) return;
      const now = Date.now();
      if (!force && now - this._systemMediaLastSent < 3000) return;
      this._systemMediaLastSent = now;
      this._systemMediaActive = true;
      const duration = Number(this.audio.duration) > 0 && Number.isFinite(this.audio.duration)
        ? this.audio.duration : Number(song.duration) || 0;
      systemMedia.update({
        title: song.title || 'Shining Music',
        artist: song.artistName || this.getArtistName(song.artistId),
        durationMs: Math.round(Math.max(0, duration) * 1000),
        positionMs: Math.round(Math.max(0, this.audio.currentTime || 0) * 1000),
        playing: this.isPlaying,
      }).catch(error => console.warn('[SystemMedia] 状态同步失败:', error));
    },
    initWebMediaSession() {
      if (!webMediaSessionSupported) return;
      const ms = navigator.mediaSession;
      const setHandler = (action, handler) => {
        try { ms.setActionHandler(action, handler); } catch { /* unsupported action */ }
      };
      setHandler('play', () => {
        if (!this.isPlaying) this.togglePlay();
      });
      setHandler('pause', () => {
        if (this.isPlaying) this.togglePlay();
      });
      setHandler('previoustrack', () => {
        if (this.hasPrev) this.playPrev();
      });
      setHandler('nexttrack', () => {
        if (this.hasNext) this.playNext();
      });
      setHandler('seekto', (details) => {
        if (!this.audio.src || !Number.isFinite(details?.seekTime)) return;
        const maxDur = Number.isFinite(this.audio.duration) && this.audio.duration > 0
          ? this.audio.duration : (Number(this.duration) || 0);
        const target = Math.max(0, maxDur > 0 ? Math.min(details.seekTime, maxDur) : details.seekTime);
        if (details.fastSeek && typeof this.audio.fastSeek === 'function') {
          this.audio.fastSeek(target);
        } else {
          this.audio.currentTime = target;
        }
        this.currentTime = this.audio.currentTime || target;
        this.lastKnownAudioTime = this.currentTime;
        if (this.offlineMode) this.persistOfflineState();
        this.syncWebMediaPositionState(true);
      });
      setHandler('seekbackward', (details) => {
        if (!this.audio.src) return;
        const offset = Number.isFinite(details?.seekOffset) ? details.seekOffset : 10;
        const target = Math.max(0, (this.audio.currentTime || 0) - offset);
        this.audio.currentTime = target;
        this.currentTime = target;
        this.lastKnownAudioTime = target;
        if (this.offlineMode) this.persistOfflineState();
        this.syncWebMediaPositionState(true);
      });
      setHandler('seekforward', (details) => {
        if (!this.audio.src) return;
        const offset = Number.isFinite(details?.seekOffset) ? details.seekOffset : 10;
        const maxDur = Number.isFinite(this.audio.duration) && this.audio.duration > 0
          ? this.audio.duration : (Number(this.duration) || 0);
        const raw = (this.audio.currentTime || 0) + offset;
        const target = maxDur > 0 ? Math.min(raw, maxDur) : raw;
        this.audio.currentTime = target;
        this.currentTime = target;
        this.lastKnownAudioTime = target;
        if (this.offlineMode) this.persistOfflineState();
        this.syncWebMediaPositionState(true);
      });
    },
    clearWebMediaSession() {
      if (!webMediaSessionSupported) return;
      const ms = navigator.mediaSession;
      for (const action of ['play', 'pause', 'previoustrack', 'nexttrack', 'seekto', 'seekbackward', 'seekforward']) {
        try { ms.setActionHandler(action, null); } catch { /* ignore */ }
      }
      try { ms.metadata = null; } catch { /* ignore */ }
      try { ms.playbackState = 'none'; } catch { /* ignore */ }
      this._webMediaMetaKey = '';
    },
    syncWebMediaSession(force = false) {
      if (!webMediaSessionSupported) return;
      const ms = navigator.mediaSession;
      const song = this.currentSong;
      if (!song?.id || !this.audio.src) {
        if (!this.selectingSong) {
          try { ms.playbackState = 'none'; } catch { /* ignore */ }
          try { ms.metadata = null; } catch { /* ignore */ }
          this._webMediaMetaKey = '';
        }
        return;
      }
      try {
        ms.playbackState = this.isPlaying ? 'playing' : 'paused';
      } catch { /* ignore */ }
      const title = song.title || 'Shining Music';
      const artist = song.artistName || this.getArtistName(song.artistId);
      const rawCover = song.coverUrl || this.defaultCover || '';
      let coverAbs = '';
      if (rawCover) {
        try {
          coverAbs = new URL(rawCover, window.location.origin).href;
        } catch {
          coverAbs = rawCover;
        }
      }
      const metaKey = `${song.id}|${title}|${artist}|${coverAbs}`;
      if (force || metaKey !== this._webMediaMetaKey) {
        this._webMediaMetaKey = metaKey;
        if (typeof window !== 'undefined' && typeof window.MediaMetadata === 'function') {
          try {
            ms.metadata = new window.MediaMetadata({
              title,
              artist,
              album: 'Shining Music',
              artwork: coverAbs ? [{ src: coverAbs }] : [],
            });
          } catch { /* ignore */ }
        }
      }
      this.syncWebMediaPositionState(force);
    },
    syncWebMediaPositionState(force = false) {
      if (!webMediaSessionSupported || typeof navigator.mediaSession.setPositionState !== 'function') return;
      if (!this.currentSong?.id || !this.audio.src) return;
      const now = Date.now();
      if (!force && now - this._webMediaPosLastSent < 3000) return;
      const rawDuration = Number(this.audio.duration) > 0 && Number.isFinite(this.audio.duration)
        ? this.audio.duration : Number(this.duration);
      if (!Number.isFinite(rawDuration) || rawDuration <= 0) return;
      const rawPosition = Number(this.audio.currentTime);
      const position = Number.isFinite(rawPosition)
        ? Math.max(0, Math.min(rawPosition, rawDuration)) : 0;
      const playbackRate = Number.isFinite(this.audio.playbackRate) && this.audio.playbackRate > 0
        ? this.audio.playbackRate : 1;
      this._webMediaPosLastSent = now;
      try {
        navigator.mediaSession.setPositionState({
          duration: rawDuration,
          playbackRate,
          position,
        });
      } catch { /* ignore */ }
    },
    onAudioSeeked() {
      this.currentTime = this.audio.currentTime || 0;
      this.lastKnownAudioTime = this.currentTime;
      this.syncSystemMediaState(true);
    },
    handleVisibilityChange() {
      if (document.visibilityState === 'visible') {
        this.syncAudioPlayState();
        this.currentTime = this.audio.currentTime || 0;
        this.lastKnownAudioTime = this.currentTime;
        if (!useNativeAudioOutput && this.isPlaying && this.audioContext?.state === 'suspended') {
          this.audioContext.resume().catch(() => {});
        }
        this.syncSystemMediaState(true);
      } else if (document.visibilityState === 'hidden') {
        if (this.isPlaying) {
          this.syncSystemMediaState(true);
          this.prefetchNextSong();
        }
      }
    },
    refreshNetworkHint() { this.networkOnline = navigator.onLine; },
    validOnline(playId, accountId, songId) {
      return !this.offlineMode && this._playSeq === playId &&
        String(this.userId ?? '0') === String(accountId ?? '0') &&
        (songId == null || String(this.currentSong?.id) === String(songId));
    },
    captureOnlinePrior() {
      if (this.offlineMode || this._onlinePendingPrior || !this.currentSong?.id || !this.audio.src) return;
      this._onlinePendingPrior = {
        song: this.currentSong, src: this.audio.src, position: this.audio.currentTime,
        session: this.currentPlaySessionId, lyrics: [...this.allLyrics],
        playlist: [...this.playlist], index: this.currentIndex,
        shuffleHistory: [...this.shuffleHistory], shuffleHistoryIndex: this.shuffleHistoryIndex,
      };
    },
    clearSource() {
      this.audio.pause();
      this.audio.removeAttribute('src');
      this.audio.load();
      this.isPlaying = false;
      this.selectingSong = false;
      this.playRequested = false;
      this.currentSong = {};
      this.currentTime = 0;
      this.duration = 0;
      this.allLyrics = [];
      this.parsedLyrics = [];
      this.bilingualLyrics = [];
      this.availableLangs = [];
      this.selectedLyricId = null;
    },
    offlineStateKey() {
      return `shining.offline.state.${this.userId == null ? '0' : String(this.userId)}`;
    },
    loadOfflineState() {
      if (!isAndroidApp) return;
      let stored = {};
      try { stored = JSON.parse(localStorage.getItem(this.offlineStateKey()) || '{}'); } catch { /* ignore invalid state */ }
      this.offlineQueue = Array.isArray(stored.queue) ? [...new Set(stored.queue.map(String).filter(id => /^[0-9]{1,20}$/.test(id)))] : [];
      this.offlineSongId = stored.songId && this.offlineQueue.includes(String(stored.songId)) ? String(stored.songId) : null;
      this._offlineSavedPosition = Number.isFinite(Number(stored.position)) && Number(stored.position) >= 0 ? Number(stored.position) : 0;
      this._offlineSavedMode = ['single', 'sequential', 'shuffle', 'stop'].includes(stored.playMode) ? stored.playMode : 'sequential';
      this._offlineSavedVolume = Number.isFinite(Number(stored.volume)) && stored.volume != null ? this.clampVolume(stored.volume) : 1;
      this._offlineSavedHistory = Array.isArray(stored.shuffleHistory) ? stored.shuffleHistory.map(String).filter(id => this.offlineQueue.includes(id)) : [];
      this._offlineSavedHistoryIndex = Number.isInteger(stored.shuffleHistoryIndex) && stored.shuffleHistoryIndex >= 0 &&
        stored.shuffleHistoryIndex < this._offlineSavedHistory.length ? stored.shuffleHistoryIndex : -1;
      this.offlineMode = stored.selectedMode === 'offline';
    },
    persistOfflineState() {
      if (!isAndroidApp) return;
      const position = this.offlineMode && this.audio.src ? this.audio.currentTime : (this._offlineSavedPosition || 0);
      localStorage.setItem(this.offlineStateKey(), JSON.stringify({
        selectedMode: this.offlineMode ? 'offline' : 'online',
        queue: [...this.offlineQueue],
        songId: this.offlineSongId,
        position: Number.isFinite(position) ? position : 0,
        playMode: this.offlineMode ? this.playMode : (this._offlineSavedMode || 'sequential'),
        volume: this.offlineMode ? this.volume : this._offlineSavedVolume,
        shuffleHistory: this.offlineMode ? this.shuffleHistory.map(String) : (this._offlineSavedHistory || []),
        shuffleHistoryIndex: this.offlineMode ? this.shuffleHistoryIndex : (this._offlineSavedHistoryIndex ?? -1),
      }));
      this.publishOfflineLibrary();
    },
    publishOfflineLibrary() {
      this.$bus.emit('offlineLibrary:state', {
        accountId: this.userId == null ? null : String(this.userId),
        offlineMode: this.offlineMode,
        queue: [...this.offlineQueue],
        cachedSongs: [...this.offlineCachedSongs],
        currentSongId: this.offlineSongId,
        error: this.offlineError,
      });
    },
    syncOfflinePlaylist() {
      if (!this.offlineMode) return;
      this.playlist = this.offlineQueueSongs.map(song => String(song.id));
      this.currentIndex = this.playlist.indexOf(String(this.offlineSongId));
      this.shuffleHistory = this.shuffleHistory.map(String).filter(id => this.playlist.includes(id));
      this.shuffleHistoryIndex = Math.min(this.shuffleHistoryIndex, this.shuffleHistory.length - 1);
    },
    async handleOfflineLibraryCommand({ accountId, action, songId, index } = {}) {
      if (!this.offlineMode || String(this.userId ?? '') !== String(accountId ?? '')) return;
      switch (action) {
        case 'refresh': await this.refreshOfflineLibrary(); break;
        case 'add': await this.addOfflineQueue(songId); break;
        case 'addAndPlay':
          await this.addOfflineQueue(songId);
          if (this.offlineQueue.includes(String(songId))) await this.playOfflineSong(songId);
          break;
        case 'remove': this.removeOfflineQueue(songId); break;
        case 'clear': this.clearOfflineQueue(); break;
        case 'move': this.moveOfflineQueue(songId, index); break;
        case 'play': await this.playOfflineSong(songId); break;
        default: return;
      }
      this.publishOfflineLibrary();
    },
    saveOfflineOnPause() {
      if (this.offlineMode) this.persistOfflineState();
    },
    async refreshOfflineLibrary() {
      this.offlineError = '';
      const accountAtStart = this.userId;
      try {
        const songs = await listCachedSongs(accountAtStart);
        if (String(accountAtStart ?? '0') === String(this.userId ?? '0')) {
          this.offlineCachedSongs = songs;
          this.syncOfflinePlaylist();
        }
      } catch (error) {
        if (String(accountAtStart ?? '0') === String(this.userId ?? '0')) this.offlineError = error.message;
      }
      this.publishOfflineLibrary();
    },
    async openOfflineLibrary() {
      this.offlineLibraryOpen = !this.offlineLibraryOpen;
      if (this.offlineLibraryOpen) await this.refreshOfflineLibrary();
    },
    offlineQueueTitle(songId) {
      return this.offlineQueueSongs.find(song => String(song.id) === String(songId))?.title || `歌曲 ${songId}`;
    },
    async addOfflineQueue(songId) {
      const id = String(songId);
      if (this.offlineQueue.includes(id)) return;
      const accountAtStart = this.userId;
      try {
        const cached = await getCachedSong(id, accountAtStart);
        if (String(this.userId ?? '0') !== String(accountAtStart ?? '0')) return;
        if (cached.status !== 'READY') throw new Error(`歌曲 ${id} 尚未完成缓存，不能加入离线列表`);
        if (this.offlineQueue.includes(id)) return;
        if (!this.offlineCachedSongs.some(song => String(song.id) === id)) {
          this.offlineCachedSongs.push({ ...cached.metadata, id, sizeBytes: cached.sizeBytes });
        }
        this.offlineQueue.push(id);
        this.syncOfflinePlaylist();
        this.persistOfflineState();
      } catch (error) { this.offlineError = error.message; }
    },
    resetOfflineCurrent() {
      ++this._playSeq;
      this.audio.pause();
      this.audio.removeAttribute('src');
      this.audio.load();
      this.isPlaying = false;
      this.currentSong = {};
      this.currentTime = 0;
      this.duration = 0;
      this.offlineSongId = null;
      this._offlineSavedPosition = 0;
      this.allLyrics = [];
      this.parsedLyrics = [];
      this.bilingualLyrics = [];
      this.currentIndex = -1;
    },
    removeOfflineQueue(songId) {
      const id = String(songId);
      if (!this.offlineQueue.includes(id)) return;
      this.offlineQueue = this.offlineQueue.filter(item => item !== id);
      this.shuffleHistory = this.shuffleHistory.filter(item => String(item) !== id);
      this.shuffleHistoryIndex = Math.min(this.shuffleHistoryIndex, this.shuffleHistory.length - 1);
      this._offlineSavedHistory = (this._offlineSavedHistory || []).filter(item => item !== id);
      this._offlineSavedHistoryIndex = Math.min(this._offlineSavedHistoryIndex ?? -1, this._offlineSavedHistory.length - 1);
      if (id === this.offlineSongId) {
        if (this.offlineMode) this.resetOfflineCurrent();
        else { this.offlineSongId = null; this._offlineSavedPosition = 0; }
      }
      this.syncOfflinePlaylist();
      this.persistOfflineState();
    },
    moveOfflineQueue(songId, toIndex) {
      const id = String(songId);
      const playable = this.offlineQueueSongs.map(song => String(song.id));
      const fromIndex = playable.indexOf(id);
      if (fromIndex < 0 || !Number.isInteger(toIndex) || toIndex < 0 || toIndex >= playable.length) return;
      playable.splice(fromIndex, 1);
      playable.splice(toIndex, 0, id);
      const playableSet = new Set(playable);
      let playableIndex = 0;
      this.offlineQueue = this.offlineQueue.map(item => playableSet.has(String(item)) ? playable[playableIndex++] : item);
      this.syncOfflinePlaylist();
      this.persistOfflineState();
    },
    clearOfflineQueue() {
      if (!this.offlineQueue.length) return;
      if (this.offlineMode) this.resetOfflineCurrent();
      else { this.offlineSongId = null; this._offlineSavedPosition = 0; }
      this.offlineQueue = [];
      this.playlist = this.offlineMode ? [] : this.playlist;
      this.shuffleHistory = this.offlineMode ? [] : this.shuffleHistory;
      this.shuffleHistoryIndex = this.offlineMode ? -1 : this.shuffleHistoryIndex;
      this._offlineSavedHistory = [];
      this._offlineSavedHistoryIndex = -1;
      this.persistOfflineState();
    },
    async restoreOfflineSelection() {
      const modeSeq = this._modeSeq;
      const account = this.userId;
      this.playMode = this._offlineSavedMode || 'sequential';
      this.applyVolume(this._offlineSavedVolume ?? 1);
      this.shuffleHistory = [...(this._offlineSavedHistory || [])];
      this.shuffleHistoryIndex = this._offlineSavedHistoryIndex ?? -1;
      await this.refreshOfflineLibrary();
      if (!this.offlineMode || modeSeq !== this._modeSeq || String(account ?? '0') !== String(this.userId ?? '0')) return;
      this.syncOfflinePlaylist();
      if (this.currentIndex !== -1) await this.playOfflineSong(this.offlineSongId, false);
    },
    async switchToOffline() {
      if (this.offlineMode) return;
      const switchId = ++this._modeSeq;
      this._onlineRoute = this.$route.path;
      ++this._playSeq;
      ++this._lastPlaylistLoadId;
      this._prefetchedSong = null;
      this._pendingShuffleNextId = null;
      if (this._saveStateTimer) clearTimeout(this._saveStateTimer);
      this.savePlaybackStateNow();
      this.reportPlayEnd('switch');
      const previous = this._onlinePendingPrior;
      this.onlineSnapshot = {
        song: previous?.song || this.currentSong,
        src: previous?.src || this.audio.src,
        position: previous?.position ?? this.audio.currentTime,
        playlist: previous?.playlist || [...this.playlist], index: previous?.index ?? this.currentIndex, playMode: this.playMode,
        session: previous?.session ?? this.currentPlaySessionId,
        lyrics: previous?.lyrics || [...this.allLyrics], volume: this.volume,
        shuffleHistory: previous?.shuffleHistory || [...this.shuffleHistory],
        shuffleHistoryIndex: previous?.shuffleHistoryIndex ?? this.shuffleHistoryIndex,
      };
      this._onlinePendingPrior = null;
      this.audio.pause();
      this.offlineMode = true;
      this.clearSource();
      this.currentPlaySessionId = null;
      this.persistOfflineState();
      window.dispatchEvent(new Event('offlineModeChanged'));
      if (!['/my-music', '/playlists', '/playlist/local'].includes(this.$route.path)) await this.$router.replace('/my-music');
      if (switchId !== this._modeSeq || !this.offlineMode) return;
      try { await setNativeOfflineMode(true); } catch (error) { this.offlineError = error.message; }
      if (switchId !== this._modeSeq || !this.offlineMode) return;
      await this.restoreOfflineSelection();
      if (switchId !== this._modeSeq || !this.offlineMode) return;
      this.persistOfflineState();
    },
    async switchToOnline() {
      if (!this.offlineMode) return;
      const switchId = ++this._modeSeq;
      ++this._playSeq;
      this._offlineSavedPosition = this.audio.currentTime;
      this._offlineSavedMode = this.playMode;
      this._offlineSavedVolume = this.volume;
      this._offlineSavedHistory = this.shuffleHistory.map(String);
      this._offlineSavedHistoryIndex = this.shuffleHistoryIndex;
      this.persistOfflineState();
      this.offlineMode = false;
      this.clearSource();
      this.persistOfflineState();
      window.dispatchEvent(new Event('offlineModeChanged'));
      try { await setNativeOfflineMode(false); } catch (error) { this.offlineError = error.message; }
      if (switchId !== this._modeSeq || this.offlineMode) return;
      if (this.onlineSnapshot) {
        const prior = this.onlineSnapshot;
        this.currentSong = prior.song;
        this.currentPlaySessionId = prior.session;
        this.playlist = prior.playlist;
        this.currentIndex = prior.index;
        this.playMode = prior.playMode;
        this.applyVolume(prior.volume);
        this.shuffleHistory = prior.shuffleHistory;
        this.shuffleHistoryIndex = prior.shuffleHistoryIndex;
        if (prior.src) {
          this.audio.src = prior.src;
          try { await this.waitForAudioMetadata(); }
          catch (error) {
            if (switchId === this._modeSeq && !this.offlineMode) {
              this.clearSource();
              this.offlineError = `在线播放音源不可用：${error.message}`;
            }
          }
          if (switchId !== this._modeSeq || this.offlineMode) return;
          if (this.audio.src) {
            this.audio.currentTime = Math.min(prior.position || 0, Math.max(0, this.audio.duration - 0.1));
            this.currentTime = this.audio.currentTime;
            this.audio.pause();
          }
        }
        if (this.audio.src) {
          this.allLyrics = prior.lyrics;
          this.selectedLyricId = this.allLyrics[0]?.id ?? null;
          this.loadSelectedLyrics();
        }
        this.onlineSnapshot = null;
      } else if (this.userId) {
        await Promise.all([this.loadCurrentPlaylist(), this.restorePlaybackState()]);
      }
      if (switchId !== this._modeSeq || this.offlineMode) return;
      this.persistOfflineState();
      if (this.$route.path === '/playlist/local') await this.$router.replace(this._onlineRoute || '/my-music');
    },
    waitForAudioMetadata() {
      return new Promise((resolve, reject) => {
        let timeout;
        const cleanup = () => {
          clearTimeout(timeout);
          this.audio.removeEventListener('loadedmetadata', loaded);
          this.audio.removeEventListener('error', failed);
        };
        const loaded = () => { cleanup(); resolve(); };
        const failed = () => { cleanup(); reject(new Error('音频文件不可播放')); };
        timeout = setTimeout(() => { cleanup(); reject(new Error('音频元信息读取超时')); }, 12000);
        this.audio.addEventListener('loadedmetadata', loaded);
        this.audio.addEventListener('error', failed);
        if (this.audio.readyState >= 1) loaded();
      });
    },
    async playOfflineSong(songId, startPlaying = true) {
      if (!this.offlineMode) return;
      const playId = ++this._playSeq;
      const accountAtStart = this.userId;
      this.offlineError = '';
      this.selectingSong = true;
      this.playRequested = startPlaying;
      try {
        if (!this.offlineQueue.includes(String(songId))) throw new Error(`歌曲 ${songId} 不在离线列表中`);
        const cached = await getCachedSong(songId, accountAtStart);
        if (this._playSeq !== playId || !this.offlineMode || String(this.userId ?? '0') !== String(accountAtStart ?? '0')) return;
        if (cached.status !== 'READY') throw new Error(cached.status === 'MISSING' ? `歌曲 ${songId} 的本地文件不存在或已损坏` : `歌曲 ${songId} 不可离线播放（${cached.status}）`);
        const resumePosition = !startPlaying && String(songId) === this.offlineSongId ? this._offlineSavedPosition : 0;
        this.audio.pause();
        // Pause and source changes may dispatch timeupdate; do not persist a stale position.
        this._offlineSavedPosition = resumePosition || 0;
        this.audio.src = cached.audioUri;
        this.offlineSongId = String(songId);
        this.currentSong = { ...cached.metadata, id: songId, fileUrl: cached.audioUri,
          coverUrl: cached.coverUri || null };
        if (this.currentSong.artistId != null) {
          this.artistNameCache[this.currentSong.artistId] = cached.metadata.artistName;
        }
        this.currentPlaySessionId = null;
        this.actualListenedTime = 0;
        this.lastKnownAudioTime = 0;
        this.allLyrics = cached.lyrics;
        this.selectedLyricId = this.allLyrics[0]?.id ?? null;
        if (this.allLyrics[0]?.languageMsg) this.selectedLang = normalizeLyricLang(this.allLyrics[0].languageMsg);
        this.loadSelectedLyrics();
        this.playlist = [...this.offlineQueue];
        this.currentIndex = this.playlist.indexOf(String(songId));
        this.currentTime = 0;
        this.duration = cached.metadata.duration || 0;
        this.audio.load();
        await this.waitForAudioMetadata();
        if (this._playSeq !== playId || !this.offlineMode || String(this.userId ?? '0') !== String(accountAtStart ?? '0')) return;
        if (resumePosition > 0) {
          this.audio.currentTime = Math.min(resumePosition, Math.max(0, this.audio.duration - 0.1));
          this.currentTime = this.audio.currentTime;
        }
        this.isPlaying = false;
        this.persistOfflineState();
        this.selectingSong = false;
        if (startPlaying && this.playRequested) {
          this.ensureAudioContext();
          this.applyVolumeGain(cached.metadata);
          if (this.audioContext?.state === 'suspended') await this.audioContext.resume();
          if (this._playSeq !== playId || !this.offlineMode || !this.playRequested) return;
          await this.audio.play();
          if (!this.playRequested) this.audio.pause();
        }
        this.persistOfflineState();
      } catch (error) {
        if (this._playSeq === playId && this.offlineMode) {
          this.resetOfflineCurrent();
          this.offlineError = error.message;
          this.persistOfflineState();
        }
      }
    },
    syncAudioPlayState() {
      this.isPlaying = !this.audio.paused && !this.audio.ended && !this.audio.error;
    },
    broadcastPlaybackState() {
      const state = {
        songId: this.currentSong?.id ? Number(this.currentSong.id) : null,
        currentTime: Number(this.currentTime || 0),
        duration: Number(this.duration || 0),
        isPlaying: !!this.isPlaying,
      };
      if (typeof window !== 'undefined') {
        window.__SHINING_PLAYBACK_STATE__ = state;
      }
      this.$bus.emit('playbackStateChanged', state);
    },
    async restorePlaybackState() {
      if (!this.userId || this.offlineMode) return;
      const playId = this._playSeq;
      const account = this.userId;
      try {
        const res = await musicApi.getPlaybackState(account);
        if (!this.validOnline(playId, account) || this.selectingSong) return;
        if (res.data && res.data.passed && res.data.data) {
          const state = res.data.data;
          if (state.playMode) {
            this.playMode = state.playMode;
          }
          if (state.volume !== undefined && state.volume !== null) {
            this.applyVolume(parseFloat(state.volume));
          }
          if (state.lastSongId) {
            const songId = parseInt(state.lastSongId);
            if (songId > 0) {
              // Loading the last selection must not create a play record or start downloading.
              const detail = await musicApi.getSongDetailsInfo(songId, account);
              if (!this.validOnline(playId, account) || this.selectingSong) return;
              const song = detail.data?.passed && detail.data.data;
              if (!song?.fileUrl) return;
              this.currentSong = song;
              this.audio.src = song.fileUrl;
              await this.waitForAudioMetadata();
              if (!this.validOnline(playId, account, songId)) return;
              const position = Math.max(0, Number(state.lastPosition) || 0);
              this.audio.currentTime = Math.min(position, Math.max(0, this.audio.duration - 0.1));
              this.currentTime = this.audio.currentTime;
              this.audio.pause();
              this.isPlaying = false;
              this.allLyrics = Array.isArray(song.allLyrics) ? song.allLyrics : [];
              this.selectedLyricId = this.allLyrics[0]?.id ?? null;
              this.loadSelectedLyrics();
              this.ensureArtistNameLoaded(song.artistId, playId, account);
            }
          }
        }
      } catch (e) { /* ignore restore failure */ }
    },
    debounceSavePlaybackState() {
      if (this._saveStateTimer) clearTimeout(this._saveStateTimer);
      this._saveStateTimer = setTimeout(() => this.savePlaybackStateNow(), 500);
    },
    savePlaybackStateNow() {
      if (this.offlineMode) {
        this.persistOfflineState();
        return;
      }
      if (!this.userId) return;
      const previous = this.selectingSong && this._onlinePendingPrior;
      const state = {
        playMode: this.playMode,
        lastSongId: previous?.song?.id ? String(previous.song.id) : (this.currentSong?.id ? String(this.currentSong.id) : ''),
        lastPosition: String(previous?.position ?? (this.audio.currentTime || 0)),
        volume: String(this.volume),
      };
      musicApi.savePlaybackState(this.userId, state).catch(() => {});
    },
    onBeforeUnload() {
      if (this.offlineMode) this.persistOfflineState();
      else this.savePlaybackStateNow();
    },
    showApiError(message, prefix = '') {
      if (this.offlineMode) return;
      const loginExpiredText = '登录已过期，请重新登录';
      const msg = message || '';
      const fullMessage = prefix ? prefix + msg : msg;
      const sourceText = msg || fullMessage;
      if (sourceText && sourceText.indexOf(loginExpiredText) !== -1) {
        if (window.__LOGIN_EXPIRED_ALERT_SHOWN__) {
          return;
        }
        window.__LOGIN_EXPIRED_ALERT_SHOWN__ = true;
        alert(loginExpiredText);
      } else {
        alert(fullMessage || prefix || '未知错误');
      }
    },
    async ensureArtistNameLoaded(artistId, playId = this._playSeq, account = this.userId) {
      if (!artistId || this.artistNameCache[artistId]) {
        return;
      }
      try {
        const res = await musicApi.getSingerBaseInfo(artistId);
        if (!this.validOnline(playId, account)) return;
        const name =
            res.data && res.data.passed && res.data.data && res.data.data.name
                ? res.data.data.name
                : `歌手 ${artistId}`;
        this.artistNameCache[artistId] = name;
        if (this.currentSong?.artistId === artistId) {
          this.syncSystemMediaState(true);
        }
      } catch (error) {
        if (this.validOnline(playId, account)) this.artistNameCache[artistId] = `歌手 ${artistId}`;
      }
    },
    async ensureArtistNames(songs) {
      if (!Array.isArray(songs) || !songs.length) {
        return;
      }
      const ids = [
        ...new Set(
            songs
                .map(song => song && song.artistId)
                .filter(id => id !== null && id !== undefined)
        ),
      ];
      await Promise.all(ids.map(id => this.ensureArtistNameLoaded(id)));
    },
    getArtistName(artistId) {
      if (this.offlineMode && this.currentSong?.artistId === artistId && this.currentSong?.artistName) {
        return this.currentSong.artistName;
      }
      if (this.offlineMode) {
        return this.offlineCachedSongs.find(song => String(song.artistId) === String(artistId))?.artistName || '未知歌手';
      }
      if (!artistId) {
        return '未知歌手';
      }
      return this.artistNameCache[artistId] || `歌手 ${artistId}`;
    },

    async handleUserStateChange() {
      const token = localStorage.getItem('token');
      let userBase = {};
      try { userBase = JSON.parse(localStorage.getItem('userBase') || '{}'); } catch (e) { /* ignore */ }
      const newUserId = userBase.id ?? null;

      if (String(this.userId ?? '0') !== String(newUserId ?? '0') && this.offlineMode) {
        ++this._modeSeq;
        ++this._playSeq;
        this.audio.pause();
        this.audio.removeAttribute('src');
        this.audio.load();
        this.persistOfflineState();
        this.offlineMode = false;
        this.onlineSnapshot = null;
        this.currentSong = {};
        this.currentTime = 0;
        this.duration = 0;
        this.offlineLibraryOpen = false;
      }

      if (String(this.userId ?? '0') !== String(newUserId ?? '0')) {
        ++this._playSeq;
        ++this._modeSeq;
        ++this._lastPlaylistLoadId;
        this._prefetchedSong = null;
        this._pendingShuffleNextId = null;
        this.offlineCachedSongs = [];
        this.offlineError = '';
        this.playlist = [];
        this.currentIndex = -1;
        this.shuffleHistory = [];
        this.shuffleHistoryIndex = -1;
        this.onlineSnapshot = null;
      }

      if (token && newUserId) {
        this.userId = newUserId;
        this.loadOfflineState();
        this.offlineMode = false;
        await this.loadCurrentPlaylist();
      } else {
        this.reportPlayEnd('logout');
        this.userId = null;
        this.loadOfflineState();
        this.offlineMode = false;
        this.currentPlaylistId = null;
        this.currentPlaylistSongs = [];
        this.playlist = [];
        this.currentIndex = -1;
        this.isPlaying = false;
        this.audio.pause();
        this.audio.src = '';
        this.currentTime = 0;
        this.duration = 0;
        this.currentSong = {};
      }
    },

    async handlePlaySongEvent({ songId, playlist, index, source, skipServerSync }) {
      if (this.offlineMode) {
        if (source === 'offline' && this.offlineQueue.includes(String(songId))) await this.playOfflineSong(songId);
        return;
      }
      this.captureOnlinePrior();
      const eventId = ++this._playSeq;
      const account = this.userId;
      this.playSource = source || 'unknown';
      if (this.userId) {
        await this.ensureCurrentPlaylistReady();
      }
      if (!this.validOnline(eventId, account)) return;
      if (Array.isArray(playlist) && playlist.length) {
        this._playlistSetByEvent = true;
        this.playlist = playlist;
        this.currentIndex =
            typeof index === 'number' ? index : playlist.findIndex(id => id === songId);
        if (this.userId && playlist.length > 1 && !skipServerSync) {
          this.batchLoadEventPlaylist(playlist);
        }
      } else if (this.userId && this.currentPlaylistSongs.length) {
        this._playlistSetByEvent = false;
        this.playlist = this.currentPlaylistSongs.map(song => song.id);
        this.currentIndex = this.playlist.indexOf(songId);
      } else {
        this._playlistSetByEvent = false;
        this.playlist = [songId];
        this.currentIndex = 0;
      }
      if (this.playMode === 'shuffle') {
        this.shuffleHistory = [songId];
        this.shuffleHistoryIndex = 0;
      }
      await this.playSong(songId);
      if (this.currentIndex < 0) {
        this.currentIndex = this.playlist.indexOf(songId);
      }
    },
    pickRandomNextIndex() {
      if (this.playlist.length <= 1) return this.playlist.length ? 0 : -1;
      let nextIndex;
      do {
        nextIndex = Math.floor(Math.random() * this.playlist.length);
      } while (nextIndex === this.currentIndex);
      return nextIndex;
    },
    peekNextSongId() {
      if (this.offlineMode || !this.playlist.length) return null;
      const mode = this.playMode;
      if (mode === 'single') {
        return useNativeAudioOutput ? null : (this.currentSong?.id ?? null);
      }
      if (mode === 'sequential') {
        const idx = this.currentIndex >= this.playlist.length - 1 ? 0 : this.currentIndex + 1;
        return this.playlist[idx] ?? null;
      }
      if (mode === 'shuffle') {
        if (this.shuffleHistoryIndex < this.shuffleHistory.length - 1) {
          return this.shuffleHistory[this.shuffleHistoryIndex + 1] ?? null;
        }
        if (this._pendingShuffleNextId != null &&
            this.playlist.includes(this._pendingShuffleNextId) &&
            (this.playlist.length === 1 || this._pendingShuffleNextId !== this.currentSong?.id)) {
          return this._pendingShuffleNextId;
        }
        const idx = this.pickRandomNextIndex();
        const pickedId = idx >= 0 ? (this.playlist[idx] ?? null) : null;
        this._pendingShuffleNextId = pickedId;
        return pickedId;
      }
      if (this._playlistSetByEvent && this.currentIndex >= 0 && this.currentIndex < this.playlist.length - 1) {
        return this.playlist[this.currentIndex + 1] ?? null;
      }
      return null;
    },
    async prefetchNextSong() {
      if (this.offlineMode) return;
      const nextId = this.peekNextSongId();
      const account = this.userId;
      const accountKey = String(account ?? '0');
      if (nextId == null) return;
      if (this._prefetchedSong &&
          String(this._prefetchedSong.songId) === String(nextId) &&
          this._prefetchedSong.accountId === accountKey &&
          this._prefetchedSong.song?.fileUrl) {
        return;
      }
      const seq = ++this._prefetchSeq;
      try {
        const res = await musicApi.getSongDetailsInfo(nextId, account);
        if (seq !== this._prefetchSeq || this.offlineMode || String(this.userId ?? '0') !== accountKey) return;
        if (res.data?.passed && res.data.data?.fileUrl) {
          this._prefetchedSong = { songId: nextId, accountId: accountKey, song: res.data.data };
          this.ensureArtistNameLoaded(res.data.data.artistId);
        }
      } catch { /* silent prefetch failure */ }
    },
    async syncSongSideEffects(song, playId, account, skipLyrics = false) {
      const songId = song?.id;
      if (!songId) return;
      if (!skipLyrics) {
        this.loadAllLyrics(songId, playId, account);
      }
      this.ensureArtistNameLoaded(song.artistId, playId, account);
      if (this.userId) {
        await this.ensureCurrentPlaylistReady();
        if (!this.validOnline(playId, account, songId)) return;
        await this.addSongToCurrentPlaylist(song, playId, account);
      }
    },
    async playSong(songId, { autoAdvance = false } = {}) {
      if (this.offlineMode) return this.playOfflineSong(songId);
      this.captureOnlinePrior();
      const playId = ++this._playSeq;
      const account = this.userId;
      const accountKey = String(account ?? '0');
      const prefetched = this._prefetchedSong &&
        String(this._prefetchedSong.songId) === String(songId) &&
        this._prefetchedSong.accountId === accountKey &&
        this._prefetchedSong.song?.fileUrl ? this._prefetchedSong.song : null;
      this._prefetchedSong = null;
      this._pendingShuffleNextId = null;
      this.selectingSong = true;
      this.playRequested = true;
      this.reportPlayEnd('switch');

      if (prefetched) {
        this.currentSong = prefetched;
        this.currentPlaySessionId = null;
        this.currentTime = 0;
        this.duration = Number(prefetched.duration) || 0;
        this.actualListenedTime = 0;
        this.lastKnownAudioTime = 0;
        this.isPlaying = false;
        const prefetchedLyrics = Array.isArray(prefetched.allLyrics) ? prefetched.allLyrics : [];
        if (prefetchedLyrics.length > 0) {
          this.allLyrics = prefetchedLyrics;
          this.selectedLyricId = this.allLyrics[0].id;
          if (this.allLyrics[0].languageMsg) {
            this.selectedLang = normalizeLyricLang(this.allLyrics[0].languageMsg);
          }
          this.loadSelectedLyrics();
        } else {
          this.allLyrics = [];
          this.selectedLyricId = null;
          this.parsedLyrics = [];
          this.bilingualLyrics = [];
          this.availableLangs = [];
        }
        this.audio.src = prefetched.fileUrl;
        this._onlinePendingPrior = null;
        this.ensureAudioContext();
        this.applyVolumeGain(this.currentSong);
        this.selectingSong = false;
        const playPromise = this.audio.play();
        this.syncSongSideEffects(this.currentSong, playId, account, prefetchedLyrics.length > 0);
        try {
          await playPromise;
          if (!this.validOnline(playId, account, songId)) return;
          if (!this.playRequested) { this.audio.pause(); return; }
          this.isPlaying = true;
          if (this.userId && this.currentSong?.id) {
            const session = generatePlaySessionId();
            this.currentPlaySessionId = session;
            musicApi.reportPlayStart({ songId: this.currentSong.id, playSessionId: session }).catch(() => {});
          }
          this.debounceSavePlaybackState();
          this.cacheCurrentOnlineSong();
          this.syncSystemMediaState(true);
          this.prefetchNextSong();
        } catch (playErr) {
          if (this._playSeq === playId) {
            this.isPlaying = false;
            console.warn('Audio play blocked:', playErr.message);
            this.syncSystemMediaState(true);
          }
        }
        return;
      }

      if (!autoAdvance) {
        this.audio.pause();
      }
      this.currentSong = {};
      this.allLyrics = [];
      this.parsedLyrics = [];
      this.bilingualLyrics = [];
      this.currentTime = 0;
      this.duration = 0;
      this.actualListenedTime = 0;
      this.lastKnownAudioTime = 0;
      this.isPlaying = false;

      try {
        const response = await musicApi.playSong(songId, account);
        if (!this.validOnline(playId, account)) return;
        if (response.data && response.data.passed) {
          this.currentSong = response.data.data;
          this.currentPlaySessionId = this.currentSong?.playSessionId || null;
          if (!this.validOnline(playId, account, songId)) return;
          const url = this.currentSong.fileUrl || '';
          if (!url) {
            this.audio.pause();
            this.audio.removeAttribute('src');
            this.audio.load();
            return;
          }
          this.audio.src = url;
          this._onlinePendingPrior = null;
          this.ensureAudioContext();
          this.applyVolumeGain(this.currentSong);
          this.selectingSong = false;
          if (!this.playRequested) {
            this.syncSongSideEffects(this.currentSong, playId, account, false);
            return;
          }
          try {
            const playPromise = this.audio.play();
            this.syncSongSideEffects(this.currentSong, playId, account, false);
            await playPromise;
            if (!this.validOnline(playId, account, songId)) return;
            if (!this.playRequested) { this.audio.pause(); return; }
            this.isPlaying = true;
            this.debounceSavePlaybackState();
            // Cache the DTO from this actual playback, never start a second online play.
            this.cacheCurrentOnlineSong();
            this.syncSystemMediaState(true);
            this.prefetchNextSong();
          } catch (playErr) {
            if (this._playSeq === playId) {
              this.isPlaying = false;
              console.warn('Audio play blocked:', playErr.message);
              this.syncSystemMediaState(true);
            }
          }
        } else {
          this.audio.pause();
          this.audio.removeAttribute('src');
          this.audio.load();
          this.showApiError(response.data ? response.data.message : '未知错误', '获取歌曲信息失败：');
        }
      } catch (error) {
        if (this.validOnline(playId, account)) {
          this.audio.pause();
          this.audio.removeAttribute('src');
          this.audio.load();
          this.showApiError(error.message, '播放歌曲失败：');
        }
      } finally {
        if (this.validOnline(playId, account)) this.selectingSong = false;
      }
    },
    cacheCurrentOnlineSong() {
      if (this.offlineMode || this.audio.paused || !this.currentSong?.id || !this.currentSong.fileUrl) return;
      const playId = this._playSeq;
      const account = this.userId;
      const songId = this.currentSong.id;
      const duration = Number(this.currentSong.duration) > 0
        ? Number(this.currentSong.duration) : this.audio.duration;
      // Some sources report duration only after loadedmetadata/durationchange.
      // updateDuration retries once the full duration becomes available.
      if (!Number.isFinite(duration) || duration <= 0) return;
      cachePlayedSong({ ...this.currentSong, duration }, account,
        () => this.validOnline(playId, account, songId)).catch(error => {
        if (!this.validOnline(playId, account, songId)) return;
        this.offlineError = `歌曲缓存未完成：${error.message}`;
        console.warn('[OfflineAudio] 歌曲缓存未完成:', error.message);
      });
    },
    playPrev() {
      if (!this.hasPrev) return;
      this.captureOnlinePrior();
      this.playSource = 'prev';
      if (this.playMode === 'shuffle') {
        if (this.shuffleHistoryIndex > 0) {
          this.shuffleHistoryIndex--;
          const prevId = this.shuffleHistory[this.shuffleHistoryIndex];
          this.currentIndex = this.playlist.indexOf(prevId);
          if (prevId != null) this.playSong(prevId);
        } else {
          let prevIndex;
          if (this.playlist.length === 1) {
            prevIndex = 0;
          } else {
            do {
              prevIndex = Math.floor(Math.random() * this.playlist.length);
            } while (prevIndex === this.currentIndex);
          }
          this.currentIndex = prevIndex;
          const prevId = this.playlist[prevIndex];
          this.shuffleHistory.unshift(prevId);
          this.shuffleHistoryIndex = 0;
          if (prevId != null) this.playSong(prevId);
        }
      } else {
        this.currentIndex -= 1;
        const prevId = this.playlist[this.currentIndex];
        if (prevId != null) this.playSong(prevId);
      }
    },
    playNext(options = {}) {
      const autoAdvance = Boolean(options && options.autoAdvance);
      if (!this.hasNext) return;
      this.captureOnlinePrior();
      this.playSource = autoAdvance ? 'auto' : 'next';
      if (this.playMode === 'shuffle') {
        if (this.shuffleHistoryIndex < this.shuffleHistory.length - 1) {
          this.shuffleHistoryIndex++;
          const nextId = this.shuffleHistory[this.shuffleHistoryIndex];
          this.currentIndex = this.playlist.indexOf(nextId);
          if (nextId != null) this.playSong(nextId, { autoAdvance });
        } else {
          let nextIndex = -1;
          if (this._pendingShuffleNextId != null) {
            const pendingIdx = this.playlist.indexOf(this._pendingShuffleNextId);
            if (pendingIdx >= 0 && (this.playlist.length === 1 || this._pendingShuffleNextId !== this.currentSong?.id)) {
              nextIndex = pendingIdx;
            }
          }
          this._pendingShuffleNextId = null;
          if (nextIndex < 0) {
            nextIndex = this.pickRandomNextIndex();
          }
          this.currentIndex = nextIndex;
          const nextId = this.playlist[nextIndex];
          this.shuffleHistory.push(nextId);
          this.shuffleHistoryIndex = this.shuffleHistory.length - 1;
          if (nextId != null) this.playSong(nextId, { autoAdvance });
        }
      } else if (this.playMode === 'sequential' && this.currentIndex >= this.playlist.length - 1) {
        this.currentIndex = 0;
        const firstId = this.playlist[0];
        if (firstId != null) this.playSong(firstId, { autoAdvance });
      } else {
        this.currentIndex += 1;
        const nextId = this.playlist[this.currentIndex];
        if (nextId != null) this.playSong(nextId, { autoAdvance });
      }
    },
    handleEnded() {
      this.reportPlayEnd('ended');
      this.playSource = 'auto';
      const mode = this.playMode;
      if (this.offlineMode && mode === 'stop') {
        this.isPlaying = false;
        this.currentTime = 0;
        this.persistOfflineState();
        return;
      }
      if (mode === 'single') {
        if (this.currentSong && this.currentSong.id) {
          this.playSong(this.currentSong.id, { autoAdvance: true });
        }
      } else if (mode === 'sequential' || mode === 'shuffle') {
        if (this.playlist.length > 0) {
          this.playNext({ autoAdvance: true });
        } else {
          this.isPlaying = false;
          this.currentTime = 0;
        }
      } else {
        if (this._playlistSetByEvent && this.currentIndex < this.playlist.length - 1) {
          this.currentIndex += 1;
          const nextId = this.playlist[this.currentIndex];
          if (nextId != null) this.playSong(nextId, { autoAdvance: true });
        } else {
          this._playlistSetByEvent = false;
          this.isPlaying = false;
          this.currentTime = 0;
        }
      }
    },
    cyclePlayMode() {
      this.showPlayModeMenu = !this.showPlayModeMenu;
    },
    setPlayMode(mode) {
      if (mode === 'single' || mode === 'sequential' || mode === 'stop' || mode === 'shuffle') {
        this.playMode = mode;
        if (mode === 'shuffle' && this.currentSong && this.currentSong.id) {
          this.shuffleHistory = [this.currentSong.id];
          this.shuffleHistoryIndex = 0;
        }
        if (this.offlineMode) this.persistOfflineState();
        else this.debounceSavePlaybackState();
      }
      this.showPlayModeMenu = false;
    },
    clampVolume(value) {
      const parsed = Number(value);
      if (Number.isNaN(parsed)) return 1;
      return Math.min(Math.max(parsed, 0), 1);
    },
    applyVolume(value) {
      const nextVolume = this.clampVolume(value);
      this.volume = nextVolume;
      this.audio.volume = nextVolume;
      if (useNativeAudioOutput) this.applyVolumeGain(this.currentSong);
      if (nextVolume > 0) {
        this.lastNonZeroVolume = nextVolume;
      }
    },
    setVolume(value) {
      this.applyVolume(value);
      if (this.offlineMode) this.persistOfflineState();
      else this.debounceSavePlaybackState();
    },
    toggleMute() {
      if (this.volume > 0) {
        this.applyVolume(0);
      } else {
        this.applyVolume(this.lastNonZeroVolume || 1);
      }
      this.showVolumePanel = true;
      if (this.offlineMode) this.persistOfflineState();
      else this.debounceSavePlaybackState();
    },
    hideVolumePanel(event) {
      if (event && event.currentTarget && event.relatedTarget && event.currentTarget.contains(event.relatedTarget)) {
        return;
      }
      this.showVolumePanel = false;
    },
    async loadCurrentPlaylist() {
      if (this.offlineMode) return;
      if (!this.userId) {
        this.currentPlaylistId = null;
        this.currentPlaylistSongs = [];
        this.syncPlaylistQueue();
        return;
      }
      const loadId = ++this._lastPlaylistLoadId;
      const account = this.userId;
      const modeSeq = this._modeSeq;
      try {
        const response = await musicApi.getCurrentPlaylist(account);
        if (this.offlineMode || this._lastPlaylistLoadId !== loadId || this._modeSeq !== modeSeq || String(this.userId) !== String(account)) return;
        if (response.data && response.data.passed) {
          const data = response.data.data || {};
          this.currentPlaylistId = data.id || null;
          this.currentPlaylistSongs = Array.isArray(data.songs) ? data.songs : [];
          await this.ensureArtistNames(this.currentPlaylistSongs);
          if (this.offlineMode || this._lastPlaylistLoadId !== loadId || this._modeSeq !== modeSeq || String(this.userId) !== String(account)) return;
          this.syncPlaylistQueue();
          this.syncCurrentSongFromPlaylist();
        }
      } catch (error) {
        console.error('加载播放列表失败', error);
      }
    },
    async ensureCurrentPlaylistReady() {
      if (!this.userId) {
        return;
      }
      if (this.currentPlaylistId) {
        return;
      }
      await this.loadCurrentPlaylist();
    },
    syncPlaylistQueue() {
      if (this.offlineMode) return;
      this._pendingShuffleNextId = null;
      if (this.userId && !this._playlistSetByEvent) {
        this.playlist = this.currentPlaylistSongs.map(song => song.id);
        if (this.currentSong && this.currentSong.id) {
          this.currentIndex = this.playlist.indexOf(this.currentSong.id);
        } else if (this.playlist.length === 0) {
          this.currentIndex = -1;
        } else if (this.currentIndex >= this.playlist.length) {
          this.currentIndex = this.playlist.length - 1;
        }
      } else if (this.playlist.length === 0) {
        this.currentIndex = -1;
      }
    },
    syncCurrentSongFromPlaylist() {
      if (!this.userId || !Array.isArray(this.currentPlaylistSongs) || !this.currentPlaylistSongs.length) {
        return;
      }
      if (this.currentSong && this.currentSong.id) {
        const matched = this.currentPlaylistSongs.find(song => song.id === this.currentSong.id);
        if (matched) {
          this.currentSong = { ...matched, ...this.currentSong };
          return;
        }
        if (this.audio.src && this.isPlaying) {
          return;
        }
      }
      if (!this.audio.src) {
        this.currentSong = { ...this.currentPlaylistSongs[0] };
        this.currentTime = 0;
        this.duration = 0;
      }
    },
    async addSongToCurrentPlaylist(song, playId = this._playSeq, account = this.userId) {
      if (!this.validOnline(playId, account, song?.id)) return;
      if (!this.userId || !this.currentPlaylistId || !song || !song.id) {
        return;
      }
      const exists = this.currentPlaylistSongs.some(item => item.id === song.id);
      if (!exists) {
        await this.ensureArtistNameLoaded(song.artistId);
        if (!this.validOnline(playId, account, song.id)) return;
        this.currentPlaylistSongs.push({
          id: song.id,
          title: song.title,
          artistId: song.artistId,
          coverUrl: song.coverUrl,
          favorite: song.favorite
        });
        this.syncPlaylistQueue();
        try {
          const response = await musicApi.managePlaylistSong({
            playlistId: this.currentPlaylistId,
            songId: song.id,
            action: 'add',
          });
          if (!response.data || !response.data.passed) {
            throw new Error(response.data ? response.data.message : '未知错误');
          }
        } catch (error) {
          if (!this.validOnline(playId, account, song.id)) return;
          console.error('添加歌曲到播放列表失败', error);
          await this.loadCurrentPlaylist();
        }
      } else {
        this.syncPlaylistQueue();
      }
    },
    async removeSongFromPlaylist(songId) {
      if (this.offlineMode) { this.removeOfflineQueue(songId); return; }
      if (!this.userId || !this.currentPlaylistId) {
        return;
      }
      const index = this.currentPlaylistSongs.findIndex(song => song.id === songId);
      if (index === -1) {
        return;
      }
      const removedSong = this.currentPlaylistSongs.splice(index, 1)[0];
      this._pendingShuffleNextId = null;
      if (this._prefetchedSong && String(this._prefetchedSong.songId) === String(songId)) {
        this._prefetchedSong = null;
      }
      this.syncPlaylistQueue();
      if (removedSong && this.currentSong && removedSong.id === this.currentSong.id) {
        this.isPlaying = false;
        this.audio.pause();
        this.audio.src = '';
        this.currentTime = 0;
        if (this.currentPlaylistSongs.length > 0) {
          const nextIdx = Math.min(index, this.currentPlaylistSongs.length - 1);
          this.currentSong = { ...this.currentPlaylistSongs[nextIdx] };
          this.currentIndex = nextIdx;
        } else {
          this.currentSong = {};
          this.currentIndex = -1;
        }
      }
      try {
        const response = await musicApi.managePlaylistSong({
          playlistId: this.currentPlaylistId,
          songId,
          action: 'remove',
        });
        if (!response.data || !response.data.passed) {
          throw new Error(response.data ? response.data.message : '未知错误');
        }
      } catch (error) {
        this.showApiError(error.message, '移除歌曲失败：');
        await this.loadCurrentPlaylist();
      }
    },
    async clearPlaylist() {
      if (this.offlineMode) { this.clearOfflineQueue(); return; }
      if (!this.userId || !this.currentPlaylistId || !this.currentPlaylistSongs.length) {
        return;
      }
      if (!confirm('确定要清空当前播放列表吗？')) {
        return;
      }
      this.reportPlayEnd('clear');
      this.audio.pause();
      this.audio.src = '';
      this.isPlaying = false;
      this.currentTime = 0;
      this.duration = 0;
      this.currentSong = {};
      this.currentPlaylistSongs = [];
      this.playlist = [];
      this.currentIndex = -1;
      this.shuffleHistory = [];
      this.shuffleHistoryIndex = -1;
      this._prefetchedSong = null;
      this._pendingShuffleNextId = null;
      this._playlistSetByEvent = false;
      this.savePlaybackStateNow();
      try {
        const response = await musicApi.clearCurrentPlaylist(this.userId);
        if (!response.data || !response.data.passed) {
          throw new Error(response.data ? response.data.message : '未知错误');
        }
      } catch (error) {
        this.showApiError(error.message, '清空播放列表失败：');
        await this.loadCurrentPlaylist();
      }
    },
    async batchLoadEventPlaylist(songIds) {
      if (this.offlineMode) return;
      const playId = this._playSeq;
      const account = this.userId;
      const playlistId = this.currentPlaylistId;
      const existingIds = new Set(this.currentPlaylistSongs.map(s => s.id));
      const toLoad = songIds.filter(id => !existingIds.has(id));
      if (!toLoad.length) return;
      const results = await Promise.all(
          toLoad.map(id =>
              musicApi.getSongBaseInfo(id, account).catch(() => null)
          )
      );
      if (!this.validOnline(playId, account) || this.currentPlaylistId !== playlistId) return;
      const newSongs = [];
      for (const res of results) {
        const song = res?.data?.passed ? res.data.data : null;
        if (song && !this.currentPlaylistSongs.some(s => s.id === song.id)) {
          this.currentPlaylistSongs.push({
            id: song.id,
            title: song.title,
            artistId: song.artistId,
            coverUrl: song.coverUrl,
            favorite: song.favorite,
          });
          newSongs.push(song);
        }
      }
      if (newSongs.length) {
        await this.ensureArtistNames(newSongs);
        if (!this.validOnline(playId, account) || this.currentPlaylistId !== playlistId) return;
        if (this.currentPlaylistId) {
          for (const song of newSongs) {
            musicApi.managePlaylistSong({
              playlistId: this.currentPlaylistId,
              songId: song.id,
              action: 'add',
            }).catch(() => {});
          }
        }
      }
    },
    playFromCurrentList(index) {
      if (this.offlineMode) {
        const id = this.offlineQueue[index];
        if (id) this.playOfflineSong(id);
        return;
      }
      const song = this.currentPlaylistSongs[index];
      if (!song) {
        return;
      }
      this.captureOnlinePrior();
      this.playSource = 'currentList';
      this._playlistSetByEvent = false;
      this.playlist = this.currentPlaylistSongs.map(s => s.id);
      this.currentIndex = index;
      this.playSong(song.id);
    },
    goToSongDetail(songId) {
      if (this.offlineMode || !songId) {
        return;
      }
      this.$router.push({ name: 'song-detail', params: { id: songId } });
    },
    openSongShare() {
      if (this.offlineMode) return;
      if (!this.currentSong?.id) return;
      this.$bus.emit('openSongShare', {
        songId: this.currentSong.id,
        currentTime: this.currentTime,
        preferredLanguage: this.selectedLang,
      });
    },
    async toggleFavoriteFromPlayer() {
      if (this.offlineMode) return;
      if (!this.currentSong || !this.currentSong.id) {
        return;
      }
      if (!this.userId) {
        alert('请先登录再收藏歌曲');
        return;
      }
      const playId = this._playSeq;
      const account = this.userId;
      const songId = this.currentSong.id;
      try {
        const response = await musicApi.toggleFavoriteSong({
          userId: this.userId,
          songId: this.currentSong.id
        });
        if (!this.validOnline(playId, account, songId)) return;
        if (response.data && response.data.passed) {
          const favorite = response.data.data?.favorite ?? false;
          this.currentSong.favorite = favorite;
          statisticsApi.reportEvent({
            userId: this.userId,
            eventType: 'FAVORITE',
            targetType: 'song',
            targetId: this.currentSong.id,
            extraData: { action: favorite ? 'add' : 'remove' },
          }).catch(() => {});
        } else {
          const msg = response.data ? response.data.message : '未知错误';
          this.showApiError(msg, '更新收藏状态失败：');
        }
      } catch (error) {
        if (this.validOnline(playId, account, songId)) this.showApiError(error.message, '更新收藏状态失败：');
      }
    },
    async loadAllLyrics(songId, playId = this._playSeq, account = this.userId) {
      if (this.offlineMode) return;
      this.allLyrics = [];
      this.selectedLyricId = null;
      this.parsedLyrics = [];
      this.bilingualLyrics = [];
      this.availableLangs = [];
      try {
        const response = await musicApi.getAllLyrics(songId);
        if (!this.validOnline(playId, account, songId)) return;
        if (response.data.passed && Array.isArray(response.data.data) && response.data.data.length > 0) {
          this.allLyrics = response.data.data;
          this.selectedLyricId = this.allLyrics[0].id;
          const firstLang = this.allLyrics[0].languageMsg;
          if (firstLang) {
            this.selectedLang = normalizeLyricLang(firstLang);
          }
          this.loadSelectedLyrics();
        }
      } catch (error) {
        console.error('[BottomBar] loadAllLyrics failed for songId=' + songId, error);
      }
    },
    loadSelectedLyrics() {
      const selectedLyric = this.allLyrics.find(lyric => lyric.id === this.selectedLyricId);
      if (selectedLyric) {
        this.parseLyrics(selectedLyric.content || '');
      } else {
        this.parsedLyrics = [];
      }
      this.buildBilingual();
    },
    parseLyrics(content) {
      this.parsedLyrics = parseLrc(content);
    },
    buildBilingual() {
      const parsed = this.parsedLyrics;
      const inlineLangs = detectLangs(parsed);
      if (inlineLangs.length > 0) {
        this.bilingualLyrics = parsed;
        this.availableLangs = orderLyricLangs(inlineLangs);
        return;
      }
      if (this.allLyrics.length >= 2) {
        const sources = this.allLyrics
          .filter(l => l.languageMsg)
          .map(l => ({ lang: normalizeLyricLang(l.languageMsg), lines: parseLrc(l.content || '') }))
          .filter(s => s.lang);
        if (sources.length >= 2) {
          this.bilingualLyrics = mergeMultiLang(sources);
          this.availableLangs = orderLyricLangs(sources.map(s => s.lang));
          return;
        }
      }
      this.bilingualLyrics = parsed;
      this.availableLangs = [];
    },
    getFirstLang(line) {
      for (const k of Object.keys(line)) {
        if (k !== 'time' && k !== 'break' && line[k]) return line[k];
      }
      return '';
    },
    timeToSeconds(timeStr) {
      return timeToSeconds(timeStr);
    },
    isActiveLine(time, index) {
      const lyrics = this.displayLyrics;
      if (!lyrics.length) return false;
      const nextLine = lyrics[index + 1];
      const isActive =
          this.currentTime >= time &&
          (!nextLine || this.currentTime < nextLine.time);
      if (isActive && this.showLyrics) {
        this.$nextTick(() => this.scrollToActiveLine(index));
      }
      return isActive;
    },
    scrollToActiveLine(index) {
      const lyricsContent = this.$refs.lyricsContent;
      if (!lyricsContent) return;
      const groups = lyricsContent.querySelectorAll('.lyrics-group');
      const target = groups && groups[index];
      if (target) {
        const scrollTop = target.offsetTop - lyricsContent.offsetTop - 50;
        if (scrollTop >= 0 && scrollTop <= lyricsContent.scrollHeight - lyricsContent.clientHeight) {
          lyricsContent.scrollTo({ top: scrollTop, behavior: 'smooth' });
        }
      }
    },
    async togglePlay() {
      if (this.selectingSong) {
        this.playRequested = !this.playRequested;
        if (!this.playRequested) this.audio.pause();
        return;
      }
      if (this.isPlaying) {
        this.playRequested = false;
        this.audio.pause();
      } else {
        if (this.offlineMode && (!this.offlineSongId || !this.offlineQueue.includes(this.offlineSongId))) return;
        if (!this.audio.src && this.currentSong && this.currentSong.fileUrl) {
          if (this.offlineMode) return;
          this.audio.src = this.currentSong.fileUrl;
        }
        if (!this.audio.src) {
          return;
        }
        this.playRequested = true;
        const playId = this._playSeq;
        const account = this.userId;
        this.ensureAudioContext();
        if (this.offlineMode) this.applyVolumeGain(this.currentSong);
        try {
          if (this.audioContext?.state === 'suspended') await this.audioContext.resume();
          if (!this.playRequested || this._playSeq !== playId || String(account ?? '0') !== String(this.userId ?? '0')) return;
          await this.audio.play();
          if (!this.playRequested || this._playSeq !== playId || String(account ?? '0') !== String(this.userId ?? '0')) { this.audio.pause(); return; }
          if (!this.offlineMode) {
            if (!this.currentPlaySessionId && this.userId && this.currentSong?.id) {
              const session = generatePlaySessionId();
              this.currentPlaySessionId = session;
              musicApi.reportPlayStart({ songId: this.currentSong.id, playSessionId: session }).catch(() => {});
            }
            this.cacheCurrentOnlineSong();
            this.prefetchNextSong();
          }
        } catch (error) {
          console.warn('Audio play blocked:', error.message);
        }
      }
      this.syncAudioPlayState();
    },
    updateProgress() {
      const now = this.audio.currentTime || 0;
      const delta = now - this.lastKnownAudioTime;
      if (delta > 0 && delta < 2) {
        this.actualListenedTime += delta;
      }
      this.lastKnownAudioTime = now;
      this.currentTime = now;
      if (this.offlineMode && this.audio.readyState >= 1 && this.offlineSongId) this.persistOfflineState();
    },
    updateDuration() {
      this.duration = this.audio.duration || 0;
      this.syncSystemMediaState(true);
      if (!this.offlineMode && !this.audio.paused) this.cacheCurrentOnlineSong();
      if (!this.offlineMode && this.currentSong?.id && this.duration > 0 && !this.currentSong.duration) {
        const dur = Math.round(this.duration);
        musicApi.updateSongDuration(this.currentSong.id, dur).catch(() => {});
      }
    },
    reportPlayEnd(reason) {
      if (this.offlineMode) return;
      if (!this.currentSong?.id || !this.userId || this.currentTime <= 1) return;
      const payload = {
        userId: this.userId,
        songId: this.currentSong.id,
        playSessionId: this.currentPlaySessionId || null,
        duration: Math.round(this.currentTime),
        totalDuration: Math.round(this.duration),
        actualListenedTime: Math.round(this.actualListenedTime),
        completed: reason === 'ended',
        source: this.playSource || 'unknown',
      };
      musicApi.reportPlayEnd(payload).catch(() => {});
      this.actualListenedTime = 0;
      this.lastKnownAudioTime = this.audio.currentTime || 0;
    },
    seek() {
      if (this.audio.src) {
        this.audio.currentTime = this.currentTime;
        this.lastKnownAudioTime = this.currentTime;
        if (this.offlineMode) this.persistOfflineState();
      }
    },
    toggleLyrics() {
      this.showLyrics = !this.showLyrics;
    },
    hasLang(lang) {
      return this.allLyrics.some(
        l => normalizeLyricLang(l.languageMsg) === lang
      );
    },
    setSingleLang(lang) {
      this.bilingualMode = false;
      this.selectedLang = lang;
      const match = this.allLyrics.find(
        l => normalizeLyricLang(l.languageMsg) === lang
      );
      if (match && match.id !== this.selectedLyricId) {
        this.selectedLyricId = match.id;
        this.loadSelectedLyrics();
      }
    },
    toggleBilingual() {
      this.bilingualMode = !this.bilingualMode;
    },
    setHighlightColor(color) {
      this.highlightColor = color;
    },
    lyricLabel(lang) {
      return lyricLangLabel(lang);
    },
    formatTime(time) {
      if (!time || isNaN(time)) return '00:00';
      const minutes = Math.floor(time / 60)
          .toString()
          .padStart(2, '0');
      const seconds = Math.floor(time % 60)
          .toString()
          .padStart(2, '0');
      return `${minutes}:${seconds}`;
    },

    ensureAudioContext() {
      // Web Audio can be suspended when Android or a mobile browser backgrounds the page,
      // silencing the HTMLAudioElement connected to it even if playback continues.
      if (useNativeAudioOutput) return;
      if (this.audioContext) {
        if (this.audioContext.state === 'suspended') {
          this.audioContext.resume();
        }
        return;
      }
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return;
      this.audioContext = new AudioCtx();
      this.gainNode = this.audioContext.createGain();
      const source = this.audioContext.createMediaElementSource(this.audio);
      source.connect(this.gainNode);
      this.gainNode.connect(this.audioContext.destination);
      this.audioSourceConnected = true;
    },
    applyVolumeGain(song) {
      if (useNativeAudioOutput) {
        // Keep native HTMLAudioElement output active in the background. Its
        // volume range is 0..1, so positive normalization is capped at 1.
        const gainDb = Number(song?.volumeGain ?? 0);
        const linear = Math.pow(10, (Number.isFinite(gainDb) ? gainDb : 0) / 20);
        this.audio.volume = Math.min(1, this.volume * linear);
        return;
      }
      if (!this.gainNode) return;
      const gainDb = (song && song.volumeGain != null) ? song.volumeGain : 0;
      const linear = Math.pow(10, gainDb / 20);
      this.gainNode.gain.value = Math.min(Math.max(linear, 0.05), 15.0);
    },

    // 歌词区域拖拽相关方法
    startLyricsResize(event) {
      event.preventDefault();
      this.isResizingLyrics = true;
      this.resizeStartY = event.clientY;
      this.resizeStartHeight = this.lyricsPanelHeight;
      window.addEventListener('mousemove', this.onLyricsResizing);
      window.addEventListener('mouseup', this.stopLyricsResize);
    },
    onLyricsResizing(event) {
      if (!this.isResizingLyrics) return;
      const delta = this.resizeStartY - event.clientY;
      let newHeight = this.resizeStartHeight + delta;
      if (newHeight < this.lyricsMinHeight) {
        newHeight = this.lyricsMinHeight;
      }
      if (newHeight > this.lyricsMaxHeight) {
        newHeight = this.lyricsMaxHeight;
      }
      this.lyricsPanelHeight = newHeight;
    },
    stopLyricsResize() {
      if (!this.isResizingLyrics) return;
      this.isResizingLyrics = false;
      window.removeEventListener('mousemove', this.onLyricsResizing);
      window.removeEventListener('mouseup', this.stopLyricsResize);
    }
  }
};
</script>

<style scoped>
.audio-host {
  position: absolute;
  width: 0;
  height: 0;
  overflow: hidden;
  pointer-events: none;
}
.offline-tools {
  position: fixed;
  right: 12px;
  bottom: 166px;
  z-index: 10002;
  font-family: inherit;
  display: flex;
  align-items: center;
}
.playback-mode-switch {
  display: flex;
  padding: 3px;
  border: 1px solid #cbd5e1;
  border-radius: 999px;
  background: #ffffffea;
  box-shadow: 0 3px 12px #0002;
}
.playback-mode-switch button {
  border: 1px solid #8b9dc2;
  border-radius: 999px;
  background: transparent;
  color: #334155;
  padding: 5px 10px;
  font-size: 13px;
}
.playback-mode-switch button.active {
  background: #334155;
  color: #fff;
}
.bottom-bar {
  position: fixed;
  bottom: 0;
  left: 0;
  right: 0;
  height: 104px;
  background: #fff;
  box-shadow: 0 -2px 4px rgba(0, 0, 0, 0.1);
  z-index: 1000;
  transition: height 0.3s ease;
}
.bottom-bar.expanded {
  /* 高度通过行内样式控制 */
}
/* 拖动过程中关闭过渡，避免“变形”感 */
.bottom-bar.resizing {
  transition: none;
}

.fixed-bar {
  --bar-control-shift: 8px;
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  display: flex;
  align-items: center;
  padding: 14px 24px;
  gap: 22px;
  height: 104px;
  z-index: 3;
}
.player-tools {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  flex: 0 0 160px;
  transform: translate(-34px, var(--bar-control-shift));
  z-index: 4;
}
.volume-area {
  position: absolute;
  right: 52px;
  top: calc(50% + var(--bar-control-shift));
  display: flex;
  align-items: center;
  justify-content: center;
  width: 46px;
  height: 46px;
  transform: translateY(-50%);
  z-index: 8;
  pointer-events: auto;
}
.song-info {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: 1;
  transform: translateY(var(--bar-control-shift));
}
.current-song-link {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  padding: 0;
  border: none;
  color: inherit;
  background: transparent;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}
.current-song-link:disabled {
  cursor: default;
}
.current-song-link:not(:disabled):hover .song-details > span:first-child {
  color: #2563eb;
  text-decoration: underline;
}
.current-song-link:focus-visible {
  border-radius: 4px;
  outline: 2px solid #60a5fa;
  outline-offset: 3px;
}
.song-cover {
  width: 40px;
  height: 40px;
  object-fit: cover;
  border-radius: 4px;
}
.song-details {
  display: flex;
  flex-direction: column;
}
.song-details span {
  font-size: 14px;
}
.song-details .artist {
  font-size: 12px;
  color: #666;
}
.favorite-btn {
  width: 40px;
  height: 40px;
  border-radius: 20px;
  border: none;
  background: rgba(255, 255, 255, 0.75);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.12);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: transform 0.2s, box-shadow 0.2s, background 0.2s;
}
.favorite-btn .heart-icon {
  width: 20px;
  height: 20px;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='%23ff6b81' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M12 21s-6.3-4.35-9-8.4C1 9 2 5 5.5 4S12 8 12 8s2.5-4 6-4 4.5 3 2.5 6.6c-2.7 4.05-9 8.4-9 8.4z'/%3E%3C/svg%3E");
  background-size: contain;
  background-repeat: no-repeat;
}
.favorite-btn.active {
  background: rgba(255, 99, 132, 0.18);
  box-shadow: 0 6px 16px rgba(255, 99, 132, 0.35);
}
.favorite-btn.active .heart-icon {
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%23ff3366'%3E%3Cpath d='M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3c3.08 0 5.5 2.42 5.5 5.5 0 3.78-3.4 6.86-8.55 11.54L12 21.35z'/%3E%3C/svg%3E");
}
.favorite-btn:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 18px rgba(255, 99, 132, 0.3);
}
.player-share-btn {
  display: grid;
  width: 36px;
  height: 36px;
  flex: 0 0 auto;
  place-items: center;
  border: none;
  border-radius: 50%;
  color: #fff;
  background: linear-gradient(135deg, #818cf8, #7c3aed);
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.24);
  cursor: pointer;
}
.player-share-btn:disabled {
  opacity: 0.42;
  cursor: not-allowed;
}
.player-controls {
  flex: 2;
  display: flex;
  flex-direction: column;
  gap: 8px;
  transform: translate(-14px, var(--bar-control-shift));
}
.progress-bar {
  display: flex;
  align-items: center;
  gap: 10px;
}
.progress-bar span {
  font-size: 12px;
  color: #666;
}
.progress-slider {
  flex: 1;
  height: 4px;
  border-radius: 2px;
  background: #dfe6e9;
  appearance: none;
  cursor: pointer;
}
.progress-slider::-webkit-slider-thumb {
  appearance: none;
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: #ff6b81;
  box-shadow: 0 0 6px rgba(0, 0, 0, 0.2);
}
.control-buttons {
  display: flex;
  gap: 8px;
  justify-content: center;
  align-items: center;
}
.icon-btn {
  width: 40px;
  height: 40px;
  border-radius: 20px;
  border: 1px solid rgba(148, 163, 184, 0.7);
  background: transparent;
  box-shadow: 0 0 10px rgba(148, 163, 184, 0.35);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  padding: 0;
  backdrop-filter: blur(4px);
}
.icon-btn:hover {
  box-shadow: 0 0 14px rgba(79, 172, 254, 0.55);
  border-color: rgba(79, 172, 254, 0.9);
}
.icon-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
  box-shadow: none;
}
.play-btn {
  width: 46px;
  height: 46px;
  border-radius: 23px;
  border-color: rgba(79, 172, 254, 0.9);
  box-shadow: 0 0 16px rgba(79, 172, 254, 0.6);
}
.icon {
  display: block;
  width: 24px;
  height: 24px;
  background-repeat: no-repeat;
  background-position: center;
  background-size: contain;
}
.icon.play {
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'%3E%3Cpath d='M9 6l8 6-8 6z' fill='none' stroke='%234facfe' stroke-width='2.2' stroke-linejoin='round'/%3E%3C/svg%3E");
}
.icon.pause {
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'%3E%3Crect x='7' y='6' width='3.5' height='12' rx='1.2' fill='none' stroke='%234facfe' stroke-width='2'/%3E%3Crect x='13.5' y='6' width='3.5' height='12' rx='1.2' fill='none' stroke='%234facfe' stroke-width='2'/%3E%3C/svg%3E");
}
.icon.prev,
.icon.next {
  width: 24px;
  height: 24px;
}
.icon.prev {
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'%3E%3Cpath d='M9 6v12' stroke='%234b5563' stroke-width='2' stroke-linecap='round'/%3E%3Cpath d='M17 6l-7 6 7 6z' fill='none' stroke='%234b5563' stroke-width='2' stroke-linejoin='round'/%3E%3C/svg%3E");
}
.icon.next {
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'%3E%3Cpath d='M15 6v12' stroke='%234b5563' stroke-width='2' stroke-linecap='round'/%3E%3Cpath d='M7 6l7 6-7 6z' fill='none' stroke='%234b5563' stroke-width='2' stroke-linejoin='round'/%3E%3C/svg%3E");
}

/* 播放模式下拉样式 */
.mode-dropdown {
  position: relative;
}
.mode-btn {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 999px;
  border: none;
  background: linear-gradient(135deg, #e0f2fe, #f5f3ff);
  color: #1e293b;
  font-size: 12px;
  cursor: pointer;
  box-shadow: 0 4px 10px rgba(148, 163, 184, 0.35);
  transition: all 0.2s ease;
}
.mode-btn:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 14px rgba(148, 163, 184, 0.5);
}
.mode-current {
  font-weight: 500;
}
.mode-arrow {
  width: 0;
  height: 0;
  border-left: 4px solid transparent;
  border-right: 4px solid transparent;
  border-top: 5px solid #64748b;
}
.mode-icon {
  font-size: 12px;
}
.mode-menu {
  position: absolute;
  right: 0;
  bottom: 110%;
  min-width: 180px;
  background: #ffffff;
  border-radius: 12px;
  box-shadow: 0 12px 30px rgba(15, 23, 42, 0.18);
  padding: 8px;
  z-index: 9999;
}
.mode-menu-item {
  padding: 8px 10px;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s ease;
}
.mode-menu-item + .mode-menu-item {
  margin-top: 4px;
}
.mode-menu-item:hover {
  background: #eff6ff;
}
.mode-menu-item.active {
  background: linear-gradient(135deg, #4facfe, #38bdf8);
  color: #ffffff;
}
.mode-menu-label {
  font-size: 13px;
  font-weight: 500;
}
.mode-menu-desc {
  font-size: 11px;
  opacity: 0.8;
  margin-top: 2px;
}

.volume-control {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 46px;
  height: 46px;
}
.volume-control::before {
  content: '';
  position: absolute;
  left: 50%;
  bottom: 34px;
  width: 58px;
  height: 24px;
  transform: translateX(-50%);
}
.volume-btn {
  width: 38px;
  height: 38px;
  border-color: rgba(203, 213, 225, 0.9);
  box-shadow: none;
}
.volume-btn:hover {
  border-color: rgba(236, 65, 65, 0.75);
  box-shadow: 0 0 12px rgba(236, 65, 65, 0.18);
}
.icon.volume-high,
.icon.volume-low,
.icon.volume-muted {
  width: 21px;
  height: 21px;
}
.icon.volume-high {
  background-image: url("data:image/svg+xml,%3Csvg width='24' height='24' viewBox='0 0 24 24' fill='none' xmlns='http://www.w3.org/2000/svg'%3E%3Cpath d='M4.8 9.6v4.8h3.35L13 18.2V5.8L8.15 9.6H4.8z' fill='%23374751'/%3E%3Cpath d='M16.1 8.25c1.3 1.78 1.3 5.72 0 7.5M18.7 6.15c2.25 3.05 2.25 8.65 0 11.7' stroke='%23374751' stroke-width='1.65' stroke-linecap='round'/%3E%3C/svg%3E");
}
.icon.volume-low {
  background-image: url("data:image/svg+xml,%3Csvg width='24' height='24' viewBox='0 0 24 24' fill='none' xmlns='http://www.w3.org/2000/svg'%3E%3Cpath d='M4.8 9.6v4.8h3.35L13 18.2V5.8L8.15 9.6H4.8z' fill='%23374751'/%3E%3Cpath d='M16.1 8.25c1.3 1.78 1.3 5.72 0 7.5' stroke='%23374751' stroke-width='1.65' stroke-linecap='round'/%3E%3C/svg%3E");
}
.icon.volume-muted {
  background-image: url("data:image/svg+xml,%3Csvg width='24' height='24' viewBox='0 0 24 24' fill='none' xmlns='http://www.w3.org/2000/svg'%3E%3Cpath d='M4.8 9.6v4.8h3.35L13 18.2V5.8L8.15 9.6H4.8z' fill='%23ec4141'/%3E%3Cpath d='M16.4 9.6l4.2 4.2M20.6 9.6l-4.2 4.2' stroke='%23ec4141' stroke-width='1.8' stroke-linecap='round'/%3E%3C/svg%3E");
}
.volume-panel {
  position: absolute;
  left: 50%;
  bottom: 42px;
  width: 44px;
  height: 148px;
  padding: 11px 0 13px;
  border: 1px solid rgba(226, 232, 240, 0.95);
  border-radius: 4px;
  background: #ffffff;
  box-shadow: 0 8px 22px rgba(15, 23, 42, 0.16);
  transform: translateX(-50%);
  z-index: 10000;
  display: flex;
  flex-direction: column;
  align-items: center;
}
.volume-panel::after {
  content: '';
  position: absolute;
  left: 50%;
  bottom: -6px;
  width: 10px;
  height: 10px;
  border-right: 1px solid rgba(226, 232, 240, 0.95);
  border-bottom: 1px solid rgba(226, 232, 240, 0.95);
  background: #ffffff;
  transform: translateX(-50%) rotate(45deg);
}
.volume-value {
  height: 16px;
  line-height: 16px;
  color: #64748b;
  font-size: 11px;
  font-weight: 500;
}
.volume-slider {
  position: absolute;
  left: 50%;
  bottom: 58px;
  width: 96px;
  height: 18px;
  border-radius: 999px;
  appearance: none;
  background: linear-gradient(
      to right,
      #ec4141 0%,
      #ec4141 var(--volume-percent),
      #d7dce2 var(--volume-percent),
      #d7dce2 100%
  );
  background-size: 100% 4px;
  background-position: center;
  background-repeat: no-repeat;
  cursor: pointer;
  touch-action: none;
  transform: translateX(-50%) rotate(-90deg);
  transform-origin: center;
  z-index: 1;
}
.volume-slider:focus {
  outline: none;
}
.volume-slider::-webkit-slider-thumb {
  appearance: none;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  border: 3px solid #ec4141;
  background: #ffffff;
  box-shadow: 0 2px 6px rgba(236, 65, 65, 0.28);
}
.volume-slider::-moz-range-thumb {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  border: 3px solid #ec4141;
  background: #ffffff;
  box-shadow: 0 2px 6px rgba(236, 65, 65, 0.28);
}

.volume-fade-enter-active,
.volume-fade-leave-active {
  transition: opacity 0.15s ease, transform 0.15s ease;
}
.volume-fade-enter,
.volume-fade-enter-from,
.volume-fade-leave-to {
  opacity: 0;
  transform: translateX(-50%) translateY(4px);
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.15s ease, transform 0.15s ease;
}
.fade-enter,
.fade-leave-to {
  opacity: 0;
  transform: translateY(4px);
}

.toggle-lyrics {
  position: relative;
  height: 32px;
  padding: 0 12px 0 14px;
  border: 1px solid rgba(148, 163, 184, 0.32);
  border-radius: 999px;
  background:
      radial-gradient(circle at 0 0, rgba(186, 230, 253, 0.72), transparent 58%),
      radial-gradient(circle at 100% 100%, rgba(244, 219, 255, 0.72), transparent 58%),
      rgba(255, 255, 255, 0.82);
  color: #475569;
  font-size: 13px;
  line-height: 30px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  box-shadow:
      inset 0 1px 0 rgba(255, 255, 255, 0.78),
      0 5px 14px rgba(15, 23, 42, 0.08);
  transition: color 0.18s ease, border-color 0.18s ease, box-shadow 0.18s ease, transform 0.18s ease;
}
.toggle-lyrics::after {
  content: '';
  width: 6px;
  height: 6px;
  border-right: 1.5px solid currentColor;
  border-bottom: 1.5px solid currentColor;
  transform: rotate(-135deg);
  transform-origin: center;
  margin-top: 3px;
  transition: transform 0.18s ease, margin-top 0.18s ease;
}
.toggle-lyrics:hover {
  color: #0f172a;
  border-color: rgba(96, 165, 250, 0.68);
  box-shadow:
      inset 0 1px 0 rgba(255, 255, 255, 0.9),
      0 0 16px rgba(56, 189, 248, 0.22),
      0 8px 20px rgba(15, 23, 42, 0.1);
  transform: translateY(-1px);
}
.toggle-lyrics.open::after {
  transform: rotate(45deg);
  margin-top: -3px;
}
.toggle-lyrics.open {
  border-color: rgba(244, 114, 182, 0.42);
}

/* 歌词区域和拖拽条 */
.lyrics-panel {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  width: 100%;
  z-index: 1;
  display: flex;
  flex-direction: column;
}
.lyrics-resize-handle {
  height: 28px;
  flex-shrink: 0;
  cursor: row-resize;
  position: relative;
}
.lyrics-resize-handle::before {
  content: '';
  position: absolute;
  left: 50%;
  top: 50%;
  width: 40px;
  height: 4px;
  border-radius: 999px;
  background: #cbd5e1;
  transform: translate(-50%, -50%);
}

/* 顶部区域内部布局 */
.panel-content {
  display: flex;
  flex-direction: row;
  flex: 1;
  min-height: 0;
}

/* 播放列表列 */
.playlist-panel {
  width: 35%;
  padding: 16px;
  border-right: 1px solid #e2e8f0;
  background: #fefeff;
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}
.playlist-header {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  margin-bottom: 10px;
}
.playlist-header .title {
  font-size: 16px;
  font-weight: 600;
  color: #1e293b;
}
.playlist-header-right {
  display: flex;
  align-items: baseline;
  gap: 10px;
}
.playlist-header .subtitle {
  font-size: 12px;
  color: #94a3b8;
}
.clear-playlist-btn {
  border: none;
  background: transparent;
  color: #94a3b8;
  font-size: 12px;
  cursor: pointer;
  padding: 2px 8px;
  border-radius: 4px;
  transition: all 0.2s ease;
}
.clear-playlist-btn:hover {
  color: #ef4444;
  background: rgba(239, 68, 68, 0.08);
}
.playlist-list {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 8px;
  overflow-y: auto;
  padding-right: 6px;
}
.playlist-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  background: #f8fafc;
  cursor: pointer;
  transition: all 0.2s ease;
}
.playlist-item:hover {
  background: #e2e8f0;
}
.playlist-item.active {
  background: #dbeafe;
  box-shadow: 0 0 8px rgba(59, 130, 246, 0.35);
}
.playlist-item .order {
  width: 18px;
  text-align: center;
  font-size: 12px;
  color: #94a3b8;
}
.playlist-item .info {
  flex: 1;
  min-width: 0;
}
.playlist-item .info .name {
  display: inline;
  max-width: 100%;
  margin: 0;
  padding: 0;
  border: none;
  background: transparent;
  font-size: 14px;
  font-family: inherit;
  text-align: left;
  color: #0f172a;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  cursor: pointer;
}
.playlist-item .info .song-name-link:hover {
  color: #2563eb;
  text-decoration: underline;
}
.playlist-item .info .song-name-link:focus-visible {
  outline: 2px solid #60a5fa;
  outline-offset: 2px;
  border-radius: 4px;
}
.playlist-item .info .artist {
  margin: 0;
  font-size: 12px;
  color: #94a3b8;
}
.remove-btn {
  border: none;
  background: transparent;
  color: #ef4444;
  font-size: 12px;
  cursor: pointer;
  padding: 4px 6px;
  border-radius: 4px;
}
.remove-btn:disabled {
  color: #cbd5f5;
  cursor: not-allowed;
}
.playlist-empty {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 20px;
}

/* 歌词列 */
.lyrics-right {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.lyric-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 20px 0;
}
.lyric-header .title {
  font-weight: bold;
}
.lyric-header .controls {
  display: flex;
  gap: 10px;
  align-items: center;
}
.lyrics-select select {
  padding: 4px;
  border-radius: 4px;
  border: 1px solid #ccc;
  font-size: 14px;
  cursor: pointer;
}
.lang-select {
  display: flex;
  gap: 6px;
}
.color-select {
  display: flex;
  gap: 6px;
  flex-shrink: 0;
}
.lang-btn {
  width: 28px;
  height: 28px;
  line-height: 28px;
  text-align: center;
  border-radius: 50%;
  background: #dfe6e9;
  color: #636e72;
  font-size: 14px;
  cursor: pointer;
  transition: all 0.3s ease;
}
.lang-btn:hover {
  background: #b2bec3;
  color: #fff;
}
.lang-btn.active {
  background: #4facfe;
  color: #fff;
  box-shadow: 0 0 8px rgba(0, 0, 0, 0.2);
  transform: scale(1.1);
}
.lang-btn.disabled {
  opacity: 0.3;
  cursor: not-allowed;
  pointer-events: none;
}
.color-btn {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  cursor: pointer;
  transition: all 0.3s ease;
  border: 2px solid #fff;
}
.color-btn.pink {
  background: #ff6b81;
}
.color-btn.blue {
  background: #3498db;
}
.color-btn.purple {
  background: #9b59b6;
}
.color-btn.green {
  background: #2ecc71;
}
.color-btn:hover {
  transform: scale(1.2);
}
.color-btn.active {
  box-shadow: 0 0 6px rgba(0, 0, 0, 0.3);
  transform: scale(1.2);
}

/* 歌词内容区域随高度伸缩，并支持空状态垂直居中 */
.lyrics-content {
  flex: 1;
  padding: 20px;
  overflow-y: auto;
  background: #edf1f6;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: stretch;
}
.lyrics-content.empty {
  justify-content: center;
}
.lyrics-content.empty .no-lyric {
  margin: 0;
}

.lyrics-content.highlight-color-pink .lyric-line {
  color: #ff6b81;
}
.lyrics-content.highlight-color-blue .lyric-line {
  color: #3498db;
}
.lyrics-content.highlight-color-green .lyric-line {
  color: #2ecc71;
}
.lyrics-content.highlight-color-purple .lyric-line {
  color: #9b59b6;
}
.lyrics-content.highlight-color-pink .lyric-line.active {
  --highlight-color: #ff6b81;
  --highlight-bg: rgba(255, 107, 129, 0.2);
}
.lyrics-content.highlight-color-blue .lyric-line.active {
  --highlight-color: #3498db;
  --highlight-bg: rgba(52, 152, 219, 0.2);
}
.lyrics-content.highlight-color-green .lyric-line.active {
  --highlight-color: #2ecc71;
  --highlight-bg: rgba(46, 204, 113, 0.2);
}
.lyrics-content.highlight-color-purple .lyric-line.active {
  --highlight-color: #9b59b6;
  --highlight-bg: rgba(155, 89, 182, 0.2);
}

.lyrics-group {
  margin-bottom: 20px;
}
.lyric-line {
  font-size: 20px;
  color: #333;
  margin-bottom: 8px;
  font-family: 'LXGW WenKai', 'AR PL UKai CN', 'STKaiti', 'KaiTi', '楷体', serif;
  display: inline-block;
}
.lyric-line.active {
  color: var(--highlight-color);
  background: var(--highlight-bg);
  font-weight: 600;
  width: 100%;
  padding: 8px 0;
}
.lyric-line p {
  margin: 2px 0;
}
.lyric-primary {
  font-size: 21px;
}
.lyric-secondary {
  font-size: 16px;
  opacity: 0.55;
  margin-top: 3px !important;
  letter-spacing: 0.5px;
}
.lyric-break {
  height: 24px;
}
.bilingual-btn {
  width: auto !important;
  padding: 0 10px;
  border-radius: 18px !important;
  font-size: 13px !important;
}
.lyrics-content p:not(.lyric-line p) {
  font-size: 20px;
  color: #666;
  font-family: 'LXGW WenKai', 'AR PL UKai CN', 'STKaiti', 'KaiTi', '楷体', serif;
}
.no-lyric {
  text-align: center;
  font-size: 18px;
  color: #666;
}

.mobile-lyrics-tabs {
  display: flex;
  flex-shrink: 0;
  gap: 8px;
  padding: 0 12px 6px;
  background: #fff;
}
.mobile-lyrics-tabs button {
  flex: 1;
  padding: 6px;
  border: 0;
  border-radius: 8px;
  background: #f1f5f9;
  color: #475569;
}
.mobile-lyrics-tabs button.active {
  background: #dbeafe;
  color: #1d4ed8;
}
.mobile-lyrics-panel .panel-content {
  min-width: 0;
  overflow: hidden;
}
.mobile-lyrics-panel .playlist-panel,
.mobile-lyrics-panel .lyrics-right {
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  flex: 1 1 auto;
}
.mobile-lyrics-panel .mobile-hidden {
  display: none;
}
.mobile-lyrics-panel .playlist-header,
.mobile-lyrics-panel .lyric-header {
  flex-wrap: wrap;
  gap: 6px;
}
.mobile-lyrics-panel .lyric-header {
  padding: 6px 12px;
}
.mobile-lyrics-panel .lyric-header .controls {
  flex-wrap: wrap;
}
</style>
