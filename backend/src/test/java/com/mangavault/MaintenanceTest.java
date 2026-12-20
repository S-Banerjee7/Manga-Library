package com.mangavault;

import static org.junit.jupiter.api.Assertions.*;
import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;

class MaintenanceTest {
  @Test void onlyTheRenderProbeSucceeds() throws Exception {
    var server=Vault.pause(0);
    try (var client=HttpClient.newHttpClient()) {
      var base=URI.create("http://127.0.0.1:"+server.getAddress().getPort());
      for(var path:java.util.List.of("/index.html","/","/api/library","/api/telegram/webhook","/actuator/health")){
        var request=HttpRequest.newBuilder(base.resolve(path));
        if(path.contains("webhook"))request.POST(HttpRequest.BodyPublishers.ofString("{}"));
        var response=client.send(request.build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(path.equals("/index.html")?200:503,response.statusCode());
        assertTrue(response.body().contains("Library update"));
      }
    } finally { server.stop(0); }
  }
}
