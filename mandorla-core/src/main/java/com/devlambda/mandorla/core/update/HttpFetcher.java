package com.devlambda.mandorla.core.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public final class HttpFetcher implements Fetcher {

   private final HttpClient client = HttpClient.newBuilder()
         .connectTimeout(Duration.ofSeconds(10))
         // Downloads of release files are sent on to another server.
         .followRedirects(HttpClient.Redirect.NORMAL)
         .build();
   private final String agent;

   /// GitHub refuses requests that do not name their program.
   public HttpFetcher(String agent) {
      this.agent = agent;
   }

   @Override
   public InputStream open(URI uri) throws IOException {
      HttpRequest request = HttpRequest.newBuilder(uri)
            .header("User-Agent", agent)
            .header("Accept", "application/vnd.github+json, application/octet-stream")
            // Until the answer starts; a long download may take longer.
            .timeout(Duration.ofSeconds(30))
            .build();
      HttpResponse<InputStream> response;
      try {
         response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new InterruptedIOException("Stopped");
      }
      if (response.statusCode() == 200) return response.body();
      response.body().close();
      throw new IOException(uri.getHost() + " answered " + response.statusCode());
   }
}
