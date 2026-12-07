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
  var priceLine = null;
  var boxPrimitive = null;
  var retestMarkers = null;
  var swingMarkers = null;
  var pendingSize = null;
  var lastCandleCount = 0;

  window.onerror = function (message, source, line) {
    AppBridge.error(String(message) + ' @' + line);
  };

  function reportPixels() {
    var canvases = document.querySelectorAll('#chart canvas');
    var info = [];
    for (var i = 0; i < canvases.length; i++) {
      var canvas = canvases[i];
      try {
        var ctx = canvas.getContext('2d');
        var data = ctx.getImageData(0, 0, Math.min(canvas.width, 60), Math.min(canvas.height, 60)).data;
        var colored = 0;
        for (var p = 0; p < data.length; p += 4) {
          if (data[p] !== 255 || data[p + 1] !== 255 || data[p + 2] !== 255) colored++;
        }
        info.push(canvas.width + 'x' + canvas.height + ':' + colored);
      } catch (e) {
        info.push('read-fail');
      }
    }
    var largest = null;
    for (var j = 0; j < canvases.length; j++) {
      if (!largest || canvases[j].width * canvases[j].height > largest.width * largest.height) {
        largest = canvases[j];
      }
    }
    var center = 'none';
    if (largest) {
      try {
        var ctx2 = largest.getContext('2d');
        var px = ctx2.getImageData(
          Math.floor(largest.width / 2),
          Math.floor(largest.height / 2), 1, 1,
        ).data;
        center = px[0] + ',' + px[1] + ',' + px[2] + ',' + px[3];
      } catch (e) {
        center = 'read-fail';
      }
    }
    var range = chart ? JSON.stringify(chart.timeScale().getVisibleLogicalRange()) : 'no-chart';
    AppBridge.status(
      'canvas[' + canvases.length + '] data=' + lastCandleCount +
      ' center=' + center + ' range=' + range,
    );
  }

  window.AppResize = function (width, height) { resize(width, height); };

  function fail(e) {
    AppBridge.error(String((e && e.message) || e));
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
      chart = LightweightCharts.createChart(document.getElementById('chart'), {
        width: window.innerWidth,
        height: window.innerHeight,
        autoSize: false,
        layout: { textColor: '#1F2937' },
        timeScale: { timeVisible: true, secondsVisible: false }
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
      retestMarkers = LightweightCharts.createSeriesMarkers(candleSeries, []);
      swingMarkers = LightweightCharts.createSeriesMarkers(candleSeries, []);

      lines.pacLow = addLine(COLORS.pac, false);
      lines.pacClose = addLine(COLORS.pac, false);
      lines.pacHigh = addLine(COLORS.pac, false);
      lines.signal = addLine(COLORS.signal, false);
      lines.resTop = addLine(COLORS.resistance, true);
      lines.resBottom = addLine(COLORS.resistance, true);
      lines.supTop = addLine(COLORS.support, true);
      lines.supBottom = addLine(COLORS.support, true);

      rsiPane = chart.addPane(true);
      rsiSeries = rsiPane.addSeries(LightweightCharts.LineSeries, {
        color: COLORS.rsi,
        lineWidth: 1,
        priceLineVisible: false,
        lastValueVisible: false
      });
      rsiSeries.createPriceLine({
        price: 70,
        color: COLORS.axis,
        axisLabelVisible: true,
        title: ''
      });
      rsiSeries.createPriceLine({
        price: 30,
        color: COLORS.axis,
        axisLabelVisible: true,
        title: ''
      });
      rsiPane.setStretchFactor(0.35);

      window.App = { update: update, setViewport: setViewport, resize: resize };
      if (pendingSize) {
        resize(pendingSize.width, pendingSize.height);
        pendingSize = null;
      }
      AppBridge.status('js-ready');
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
      var times = payload.times;
      var candles = payload.candles.map(function (c, i) {
        return {
          time: times[i],
          open: c[0],
          high: c[1],
          low: c[2],
          close: c[3],
          color: BAR_COLORS[c[4]] || COLORS.up
        };
      });
      candleSeries.setData(candles);
      lastCandleCount = candles.length;
      swingMarkers.setMarkers(payload.markers.map(function (m) {
        var buy = m[1] === 0;
        return {
          time: times[m[0]],
          position: buy ? 'belowBar' : 'aboveBar',
          shape: buy ? 'arrowUp' : 'arrowDown',
          color: buy ? COLORS.up : COLORS.down,
          text: buy ? 'B' : 'S'
        };
      }));

      retestMarkers.setMarkers(payload.labels.map(function (label) {
        return {
          time: times[label[0]],
          position: 'aboveBar',
          shape: 'circle',
          color: COLORS.axis,
          text: 'Re'
        };
      }));

      boxPrimitive.setData(payload.visible.boxes ? payload.boxes : []);
      boxPrimitive.updateAllViews();
      if (boxPrimitive.requestUpdate) boxPrimitive.requestUpdate();

      Object.keys(lines).forEach(function (name) {
        var values = payload.lines[name] || [];
        lines[name].setData(lineData(times, values));
        var isIndicator = name.indexOf('pac') === 0 || name === 'signal';
        lines[name].applyOptions({ visible: isIndicator && payload.visible.pac });
      });

      rsiSeries.setData(lineData(times, payload.lines.rsi || []));
      rsiSeries.applyOptions({ visible: payload.visible.rsi });
      rsiPane.setStretchFactor(payload.visible.rsi ? 0.35 : 0);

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
      AppBridge.status('data-ok');
      setTimeout(reportPixels, 150);
    } catch (e) {
      fail(e);
    }
  }

  function resize(width, height) {
    if (!chart) {
      pendingSize = { width: width, height: height };
      return;
    }
    try {
      chart.resize(width, height, true);
      AppBridge.status('resized ' + width + 'x' + height);
    } catch (e) {
      fail(e);
    }
  }

  function setViewport(from, to) {
    try {
      chart.timeScale().setVisibleLogicalRange({ from: from, to: to });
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
