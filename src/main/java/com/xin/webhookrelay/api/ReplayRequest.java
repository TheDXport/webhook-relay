package com.xin.webhookrelay.api;

import org.hibernate.validator.constraints.URL;

// Optional body for a replay. Leave targetUrl out to use the catch URL's normal target,
// or set it to send this one copy somewhere else, e.g. http://localhost:3000/webhooks
public record ReplayRequest(@URL String targetUrl) {
}