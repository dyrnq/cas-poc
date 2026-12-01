package com.example.cas;

import org.noear.solon.core.handle.Context;
import org.pac4j.core.context.CallContext;
import org.pac4j.core.profile.ProfileManager;

public final class Pac4jSolon {
  private Pac4jSolon() {}

  public static CallContext callContext(Context context) {
    return new CallContext(new SolonWebContext(context), new SolonSessionStore());
  }

  public static ProfileManager profileManager(CallContext context) {
    return new ProfileManager(context.webContext(), context.sessionStore());
  }
}
