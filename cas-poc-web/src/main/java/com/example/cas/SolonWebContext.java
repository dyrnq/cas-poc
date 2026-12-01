package com.example.cas;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.noear.solon.core.handle.Context;
import org.pac4j.core.context.Cookie;
import org.pac4j.core.context.WebContext;

public class SolonWebContext implements WebContext {
  private final Context context;

  public SolonWebContext(Context context) {
    this.context = context;
  }

  public Context getContext() {
    return context;
  }

  @Override
  public Optional<String> getRequestParameter(String name) {
    return Optional.ofNullable(context.param(name));
  }

  @Override
  public Map<String, String[]> getRequestParameters() {
    Map<String, String[]> parameters = new LinkedHashMap<>();
    for (String name : context.paramNames()) {
      parameters.put(name, context.paramValues(name));
    }
    return parameters;
  }

  @Override
  public Optional<Object> getRequestAttribute(String name) {
    return Optional.ofNullable(context.attr(name));
  }

  @Override
  public void setRequestAttribute(String name, Object value) {
    context.attrSet(name, value);
  }

  @Override
  public Optional<String> getRequestHeader(String name) {
    return Optional.ofNullable(context.header(name));
  }

  @Override
  public String getRequestMethod() {
    return context.method();
  }

  @Override
  public String getRemoteAddr() {
    return context.remoteIp();
  }

  @Override
  public void setResponseHeader(String name, String value) {
    context.headerSet(name, value);
  }

  @Override
  public Optional<String> getResponseHeader(String name) {
    return Optional.ofNullable(context.headerOfResponse(name));
  }

  @Override
  public void setResponseContentType(String contentType) {
    context.contentType(contentType);
  }

  @Override
  public String getServerName() {
    return context.uri().getHost();
  }

  @Override
  public int getServerPort() {
    int port = context.uri().getPort();
    if (port >= 0) {
      return port;
    }
    return isSecure() ? 443 : 80;
  }

  @Override
  public String getScheme() {
    return context.uri().getScheme();
  }

  @Override
  public boolean isSecure() {
    return context.isSecure();
  }

  @Override
  public String getFullRequestURL() {
    return context.url();
  }

  @Override
  public Collection<Cookie> getRequestCookies() {
    return context.cookieNames().stream()
        .map(name -> new Cookie(name, context.cookie(name)))
        .collect(Collectors.toList());
  }

  @Override
  public void addResponseCookie(Cookie cookie) {
    org.noear.solon.core.handle.Cookie solonCookie =
        new org.noear.solon.core.handle.Cookie(cookie.getName(), cookie.getValue())
            .domain(cookie.getDomain())
            .path(cookie.getPath())
            .maxAge(cookie.getMaxAge())
            .secure(cookie.isSecure())
            .httpOnly(cookie.isHttpOnly());
    context.cookieSet(solonCookie);
  }

  @Override
  public String getPath() {
    return context.path();
  }
}
