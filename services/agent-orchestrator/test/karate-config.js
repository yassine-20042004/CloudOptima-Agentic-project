function fn() {
  var env = karate.env || 'local';
  var port = karate.properties['agent.server.port'] || '8084';
  var baseUrl = karate.properties['karate.baseUrl'] || ('http://localhost:' + port);

  karate.configure('connectTimeout', 10000);
  karate.configure('readTimeout', 10000);

  return {
    env: env,
    baseUrl: baseUrl
  };
}
