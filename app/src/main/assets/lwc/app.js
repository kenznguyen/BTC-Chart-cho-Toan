(function () {
  'use strict';

  var COLORS = {
    up: '#26A69A',
    down: '#EF5350',
    pac: '#F59E0B',
    signal: '#475569',
    rsi: '#7C3AED',
    support: '#EF4444',
    resistance: '#089981',
    axis: '#6B7280',
    lime: '#84CC16',
    red: '#EF4444',
    green: '#16A34A',
    orange: '#F97316'
  };

  var BAR_COLORS = [
    COLORS.up, COLORS.down, COLORS.lime, COLORS.red, COLORS.green, COLORS.orange
  ];

  var chart = null;
  var candleSeries = null;
  var lines = {};
  var rsiPane = null;
  var rsiSeries = null;
  var volumeSeries = null;
  var volumeAvgSeries = null;
  var rsiValueLine = null;
  var volumeValueLine = null;
  var lastRsiVisible = true;
  var priceLine = null;
  var times = [];
  var boxPrimitive = null;
  var alertMarkers = null;
  var dailyBars = false;
  var darkTheme = null;
  var viewportTimer = null;
  var lastTapAt = 0;
  var lastTapX = 0;
  var lastTapY = 0;
  var lastFullscreenAt = 0;

  function pad2(value) {
    return (value < 10 ? '0' : '') + value;
  }

  function applyTheme(dark) {
    document.body.style.background = dark ? '#0B0E14' : '#ffffff';
    chart.applyOptions({
      layout: {
        background: { color: dark ? '#0B0E14' : '#ffffff' },
        textColor: dark ? '#D1D5DB' : '#1F2937'
      },
      grid: {
        vertLines: { color: dark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.08)' },
        horzLines: { color: dark ? 'rgba(255,255,255,0.06)' : 'rgba(0,0,0,0.08)' }
      },
      rightPriceScale: { borderColor: dark ? '#374151' : '#D1D5DB' },
      timeScale: { borderColor: dark ? '#374151' : '#D1D5DB' }
    });
  }

  // Short axis labels: dates for daily bars (and at midnight), clock time otherwise.
  function formatTimeTick(time) {
    var d = new Date(time * 1000);
    if (dailyBars || (d.getHours() === 0 && d.getMinutes() === 0)) {
      return d.getDate() + '/' + (d.getMonth() + 1);
    }
    return pad2(d.getHours()) + ':' + pad2(d.getMinutes());
  }

  window.onerror = function (message, source, line) {
    AppBridge.error(String(message) + ' @' + line);
  };

  function fail(e) {
    AppBridge.error(String((e && e.message) || e));
  }

  function handleDouble() {
    var now = Date.now();
    if (now - lastFullscreenAt < 600) return;
    lastFullscreenAt = now;
    AppBridge.fullscreen();
  }

  function rgba(hex, alpha) {
    var value = parseInt(hex.slice(1), 16);
    return 'rgba(' + ((value >> 16) & 255) + ',' + ((value >> 8) & 255) + ',' +
      (value & 255) + ',' + alpha + ')';
  }

  function BoxView(primitive) {
    this.primitive = primitive;
    this.items = [];
  }

  BoxView.prototype.update = function () {
    var primitive = this.primitive;
    if (!primitive.chart || !primitive.series) {
      this.items = [];
      return;
    }
    var timeScale = primitive.chart.timeScale();
    var series = primitive.series;
    this.items = primitive.boxes.map(function (box) {
      var x1 = timeScale.logicalToCoordinate(box[1]);
      var x2 = timeScale.logicalToCoordinate(box[2]);
      var y1 = series.priceToCoordinate(box[3]);
      var y2 = series.priceToCoordinate(box[4]);
      if (x1 === null || x2 === null || y1 === null || y2 === null) return null;
      return {
        x1: Math.min(x1, x2),
        x2: Math.max(x1, x2),
        y1: Math.min(y1, y2),
        y2: Math.max(y1, y2),
        color: box[0] ? COLORS.resistance : COLORS.support
      };
    }).filter(Boolean);
  };

  BoxView.prototype.renderer = function () {
    var items = this.items;
    return {
      draw: function (target) {
        target.useBitmapCoordinateSpace(function (scope) {
          var ctx = scope.context;
          var hx = scope.horizontalPixelRatio;
          var hy = scope.verticalPixelRatio;
          items.forEach(function (item) {
            var x = item.x1 * hx;
            var y = item.y1 * hy;
            var width = (item.x2 - item.x1) * hx;
            var height = (item.y2 - item.y1) * hy;
            ctx.fillStyle = rgba(item.color, 0.10);
            ctx.fillRect(x, y, width, height);
            ctx.strokeStyle = item.color;
            ctx.lineWidth = 1;
            ctx.setLineDash([2 * hx, 2 * hx]);
            ctx.strokeRect(x, y, width, height);
            ctx.setLineDash([]);
          });
        });
      }
    };
  };

  function createBoxPrimitive() {
    var primitive = {
      boxes: [],
      chart: null,
      series: null,
      requestUpdate: null,
      views: [],
      setData: function (boxes) { this.boxes = boxes || []; },
      paneViews: function () { return this.views; },
      updateAllViews: function () { this.views.forEach(function (view) { view.update(); }); },
      attached: function (param) {
        this.chart = param.chart;
        this.series = param.series;
        this.requestUpdate = param.requestUpdate;
      },
      detached: function () {
        this.chart = null;
        this.series = null;
        this.requestUpdate = null;
      },
      updateWidth: function () {},
      updateHeight: function () {}
    };
    primitive.views = [new BoxView(primitive)];
    return primitive;
  }

  function addLine(color, dotted) {
    return chart.addSeries(LightweightCharts.LineSeries, {
      color: color,
      lineWidth: 1,
      lineStyle: dotted ? LightweightCharts.LineStyle.Dotted : LightweightCharts.LineStyle.Solid,
      priceLineVisible: false,
      lastValueVisible: false,
      crosshairMarkerVisible: false
    });
  }

  function init() {
    try {
      var element = document.getElementById('chart');
      element.style.width = window.innerWidth + 'px';
      element.style.height = window.innerHeight + 'px';
      chart = LightweightCharts.createChart(element, {
        width: window.innerWidth,
        height: window.innerHeight,
        autoSize: false,
        layout: { textColor: '#1F2937' },
        timeScale: {
          visible: true,
          borderVisible: true,
          timeVisible: true,
          secondsVisible: false,
          tickMarkFormatter: formatTimeTick
        }
      });
      candleSeries = chart.addSeries(LightweightCharts.CandlestickSeries, {
        upColor: COLORS.up,
        downColor: COLORS.down,
        borderUpColor: COLORS.up,
        borderDownColor: COLORS.down,
        wickUpColor: COLORS.up,
        wickDownColor: COLORS.down,
        priceLineVisible: false,
        lastValueVisible: false
      });
      boxPrimitive = createBoxPrimitive();
      candleSeries.attachPrimitive(boxPrimitive);
      alertMarkers = LightweightCharts.createSeriesMarkers(candleSeries, []);

      lines.pacLow = addLine(COLORS.pac, false);
      lines.pacClose = addLine(COLORS.pac, false);
      lines.pacHigh = addLine(COLORS.pac, false);
      lines.signal = addLine(COLORS.signal, false);

      rsiPane = chart.addPane(true);
      rsiSeries = rsiPane.addSeries(LightweightCharts.LineSeries, {
        priceScaleId: 'rsi',
        color: COLORS.rsi,
        lineWidth: 1,
        priceLineVisible: false,
        lastValueVisible: false
      });
      chart.priceScale('rsi', 1).applyOptions({
        scaleMargins: { top: 0.05, bottom: 0.42 },
      });
      volumeSeries = rsiPane.addSeries(LightweightCharts.HistogramSeries, {
        priceScaleId: '',
        priceFormat: { type: 'volume' },
        priceLineVisible: false,
        lastValueVisible: false
      });
      volumeAvgSeries = rsiPane.addSeries(LightweightCharts.AreaSeries, {
        priceScaleId: '',
        lineColor: '#FACC15',
        topColor: 'rgba(250,204,21,0.45)',
        bottomColor: 'rgba(250,204,21,0.08)',
        lineWidth: 2,
        priceLineVisible: false,
        lastValueVisible: false
      });
      chart.priceScale('', 1).applyOptions({
        scaleMargins: { top: 0.60, bottom: 0 },
        visible: false,
      });
      rsiPane.setStretchFactor(0.35);

      chart.subscribeCrosshairMove(function (param) {
        var index = param.time === undefined ? -1 : times.indexOf(param.time);
        AppBridge.crosshair(index);
      });

      // Double tap (or double click) opens the two-timeframe fullscreen view.
      element.addEventListener('dblclick', function (e) {
        handleDouble();
      });
      element.addEventListener('touchstart', function (e) {
        var touch = e.changedTouches[0];
        if (!touch) return;
        var now = Date.now();
        var near = Math.abs(touch.clientX - lastTapX) < 30 &&
            Math.abs(touch.clientY - lastTapY) < 30;
        if (now - lastTapAt < 350 && near) {
          lastTapAt = 0;
          handleDouble();
        } else {
          lastTapAt = now;
          lastTapX = touch.clientX;
          lastTapY = touch.clientY;
        }
      });

      // Remember the zoom per timeframe; debounce while the user pinches or pans.
      chart.timeScale().subscribeVisibleLogicalRangeChange(function (range) {
        if (!range) return;
        if (viewportTimer) clearTimeout(viewportTimer);
        viewportTimer = setTimeout(function () {
          AppBridge.viewport(range.from, range.to);
        }, 800);
      });

      window.App = { update: update, setViewport: setViewport };
      AppBridge.ready();
    } catch (e) {
      fail(e);
    }
  }

  function lineData(times, values) {
    return times.map(function (time, i) {
      var value = values[i];
      return value === null || value === undefined
        ? { time: time }
        : { time: time, value: value };
    });
  }

  function update(payload) {
    try {
      times = payload.times;
      dailyBars = times.length > 1 && (times[1] - times[0]) >= 86400;
      if (payload.dark !== darkTheme) {
        darkTheme = payload.dark;
        applyTheme(darkTheme);
      }
      var full = payload.full !== false;
      var from = full ? 0 : Math.max(0, times.length - payload.candles.length);
      var updateTimes = full ? times : times.slice(from);
      var candles = payload.candles.map(function (c, i) {
        return {
          time: times[from + i],
          open: c[0],
          high: c[1],
          low: c[2],
          close: c[3],
          color: BAR_COLORS[c[4]] || COLORS.up
        };
      });
      if (full) {
        candleSeries.setData(candles);
      } else {
        candles.forEach(function (candle) { candleSeries.update(candle); });
      }
      alertMarkers.setMarkers(payload.labels.map(function (label) {
        var breakout = label[1] === 1;
        return {
          time: times[label[0]],
          position: breakout ? 'aboveBar' : 'belowBar',
          shape: 'circle',
          color: breakout ? COLORS.resistance : COLORS.axis,
          text: breakout ? 'Br' : 'Re'
        };
      }));

      boxPrimitive.setData(payload.visible.boxes ? payload.boxes : []);
      boxPrimitive.updateAllViews();
      if (boxPrimitive.requestUpdate) boxPrimitive.requestUpdate();

      Object.keys(lines).forEach(function (name) {
        var values = payload.lines[name] || [];
        var points = lineData(updateTimes, values);
        if (full) {
          lines[name].setData(points);
        } else {
          points.forEach(function (point) {
            if (point.value !== undefined) lines[name].update(point);
          });
        }
        var isIndicator = name.indexOf('pac') === 0 || name === 'signal';
        lines[name].applyOptions({ visible: isIndicator && payload.visible.pac });
      });

      var volumes = payload.volumes || [];
      var averages = payload.volumeAvg || [];
      var flags = payload.volumeFlags || [];
      var flagColors = [null, '#FACC15', '#F97316', '#A855F7'];
      var volumePoints = volumes.map(function (value, i) {
        var flag = flags[i] || 0;
        var candle = candles[i];
        return {
          time: updateTimes[i],
          value: value,
          color: flagColors[flag] ||
            (candle.close >= candle.open ? '#22C55E' : '#EF4444')
        };
      });
      if (full) {
        volumeSeries.setData(volumePoints);
        volumeAvgSeries.setData(lineData(updateTimes, averages));
      } else {
        volumePoints.forEach(function (point) { volumeSeries.update(point); });
        lineData(updateTimes, averages).forEach(function (point) {
          if (point.value !== undefined) volumeAvgSeries.update(point);
        });
      }

      if (volumeValueLine !== null) {
        volumeSeries.removePriceLine(volumeValueLine);
        volumeValueLine = null;
      }
      var lastVolume = null;
      for (var k = volumes.length - 1; k >= 0; k--) {
        if (volumes[k] !== undefined && isFinite(volumes[k])) {
          lastVolume = volumes[k];
          break;
        }
      }
      if (lastVolume !== null) {
        volumeValueLine = volumeSeries.createPriceLine({
          price: lastVolume,
          color: '#FACC15',
          lineWidth: 2,
          axisLabelVisible: true,
          title: 'Vol'
        });
      }
      volumeSeries.applyOptions({ visible: payload.visible.rsi });
      volumeAvgSeries.applyOptions({ visible: payload.visible.rsi });

      var rsiValues = payload.lines.rsi || [];
      var rsiPoints = lineData(updateTimes, rsiValues);
      if (full) {
        rsiSeries.setData(rsiPoints);
      } else {
        rsiPoints.forEach(function (point) {
          if (point.value !== undefined) rsiSeries.update(point);
        });
      }
      if (rsiValueLine !== null) {
        rsiSeries.removePriceLine(rsiValueLine);
        rsiValueLine = null;
      }
      var lastRsi = null;
      for (var r = rsiValues.length - 1; r >= 0; r--) {
        if (rsiValues[r] !== null && rsiValues[r] !== undefined) {
          lastRsi = rsiValues[r];
          break;
        }
      }
      if (lastRsi !== null) {
        rsiValueLine = rsiSeries.createPriceLine({
          price: lastRsi,
          color: COLORS.rsi,
          axisLabelVisible: true,
          title: 'RSI'
        });
      }
      rsiSeries.applyOptions({ visible: payload.visible.rsi });
      if (payload.visible.rsi !== lastRsiVisible) {
        rsiPane.setStretchFactor(payload.visible.rsi ? 0.35 : 0);
        lastRsiVisible = payload.visible.rsi;
      }

      if (priceLine !== null) {
        candleSeries.removePriceLine(priceLine);
        priceLine = null;
      }
      if (payload.lastClose !== null) {
        priceLine = candleSeries.createPriceLine({
          price: payload.lastClose,
          color: COLORS.down,
          axisLabelVisible: true,
          title: ''
        });
      }
      AppBridge.ok();
    } catch (e) {
      fail(e);
    }
  }

  function setViewport(from, to) {
    try {
      chart.timeScale().setVisibleLogicalRange({ from: from, to: to - 1 });
    } catch (e) {
      fail(e);
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
