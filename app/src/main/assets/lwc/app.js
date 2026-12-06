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

  function fail(e) {
    AppBridge.error(String((e && e.message) || e));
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
        autoSize: true,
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
      candleSeries.setMarkers(payload.markers.map(function (m) {
        var buy = m[1] === 0;
        return {
          time: times[m[0]],
          position: buy ? 'belowBar' : 'aboveBar',
          shape: buy ? 'arrowUp' : 'arrowDown',
          color: buy ? COLORS.up : COLORS.down,
          text: buy ? 'B' : 'S'
        };
      }));

      Object.keys(lines).forEach(function (name) {
        var values = payload.lines[name] || [];
        lines[name].setData(lineData(times, values));
        var visible = name.indexOf('pac') === 0 || name === 'signal'
          ? payload.visible.pac
          : payload.visible.boxes;
        lines[name].applyOptions({ visible: visible });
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
