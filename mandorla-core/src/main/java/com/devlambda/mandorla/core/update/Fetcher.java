package com.devlambda.mandorla.core.update;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;

/// Reads from the web, so that tests can stand in for it.
public interface Fetcher {

   /// Fails unless the server answers with the content.
   InputStream open(URI uri) throws IOException;
}
