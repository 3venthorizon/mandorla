package com.devlambda.mandorla.core.update;

import java.net.URI;

/// A file attached to a release. `size` is in bytes.
public record Asset(String name, URI url, long size) {
}
