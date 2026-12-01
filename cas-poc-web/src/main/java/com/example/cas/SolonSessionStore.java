package com.example.cas;

import java.util.Optional;
import org.noear.solon.core.handle.SessionState;
import org.pac4j.core.context.WebContext;
import org.pac4j.core.context.session.SessionStore;

public class SolonSessionStore implements SessionStore {
  @Override
  public Optional<String> getSessionId(WebContext context, boolean createSession) {
    SessionState session = solonContext(context).sessionState(createSession);
    return session == null ? Optional.empty() : Optional.ofNullable(session.sessionId());
  }

  @Override
  public Optional<Object> get(WebContext context, String key) {
    SessionState session = solonContext(context).sessionState(false);
    if (session == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(session.sessionGet(key, Object.class));
  }

  @Override
  public void set(WebContext context, String key, Object value) {
    solonContext(context).sessionState().sessionSet(key, value);
  }

  @Override
  public boolean destroySession(WebContext context) {
    SessionState session = solonContext(context).sessionState(false);
    if (session == null) {
      return false;
    }
    session.sessionReset();
    return true;
  }

  @Override
  public Optional<Object> getTrackableSession(WebContext context) {
    return Optional.ofNullable(solonContext(context).sessionState(false));
  }

  @Override
  public Optional<SessionStore> buildFromTrackableSession(
      WebContext context, Object trackableSession) {
    return trackableSession instanceof SessionState ? Optional.of(this) : Optional.empty();
  }

  @Override
  public boolean renewSession(WebContext context) {
    SessionState session = solonContext(context).sessionState(false);
    if (session == null) {
      return false;
    }
    session.sessionChangeId();
    return true;
  }

  private org.noear.solon.core.handle.Context solonContext(WebContext context) {
    return ((SolonWebContext) context).getContext();
  }
}
