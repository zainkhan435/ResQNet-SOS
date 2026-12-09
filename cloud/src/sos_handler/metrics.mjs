const DEFAULT_NAMESPACE = process.env.METRIC_NAMESPACE || 'ResQNet/Cloud';

export function emitMetric(metricName, value = 1, extra = {}, log = console.log) {
  const payload = {
    _aws: {
      Timestamp: Date.now(),
      CloudWatchMetrics: [
        {
          Namespace: DEFAULT_NAMESPACE,
          Dimensions: [['Service']],
          Metrics: [{ Name: metricName, Unit: 'Count' }],
        },
      ],
    },
    Service: 'SosHandler',
    [metricName]: value,
    ...extra,
  };
  log(JSON.stringify(payload));
}

export function logEvent(level, event, details = {}, log = console.log) {
  log(JSON.stringify({
    level,
    event,
    timestamp: new Date().toISOString(),
    ...details,
  }));
}
