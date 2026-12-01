package com.example.cas;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.casbin.jcasbin.main.Enforcer;
import org.noear.solon.annotation.Controller;
import org.noear.solon.annotation.Get;
import org.noear.solon.annotation.Inject;
import org.noear.solon.annotation.Mapping;
import org.noear.solon.annotation.Post;
import org.noear.solon.core.handle.Context;
import org.pac4j.cas.client.CasClient;
import org.pac4j.core.context.CallContext;
import org.pac4j.core.credentials.Credentials;
import org.pac4j.core.exception.TechnicalException;
import org.pac4j.core.exception.http.RedirectionAction;
import org.pac4j.core.exception.http.WithLocationAction;
import org.pac4j.core.profile.ProfileManager;
import org.pac4j.core.profile.UserProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Controller
public class CasController {
  private static final Logger LOGGER = LoggerFactory.getLogger(CasController.class);

  @Inject private CasClient casClient;

  @Inject private Enforcer casbinEnforcer;

  @Get
  @Mapping("/")
  public void root(Context context) {
    context.redirect("/index");
  }

  @Get
  @Mapping(value = "/login", produces = "text/html;charset=UTF-8")
  public String login() {
    return """
    <!doctype html>
    <html lang="zh-CN">
    <head><meta charset="UTF-8"><title>Solon CAS PoC</title></head>
    <body>
        <h1>Solon CAS PoC</h1>
        <a href="/sf?client_name=casClient">使用 CAS 登录</a>
    </body>
    </html>
    """;
  }

  @Get
  @Mapping("/sf")
  public void casLogin(Context context) {
    String clientName = context.param("client_name");
    if (clientName != null && !casClient.getName().equals(clientName)) {
      context.status(400);
      context.output("Unknown CAS client");
      return;
    }

    CallContext callContext = Pac4jSolon.callContext(context);
    RedirectionAction action =
        casClient
            .getRedirectionAction(callContext)
            .orElseThrow(() -> new IllegalStateException("CAS redirection is unavailable"));
    if (action instanceof WithLocationAction withLocation) {
      context.redirect(withLocation.getLocation(), action.getCode());
    } else {
      context.status(action.getCode());
    }
  }

  @Get
  @Mapping("/callback")
  public void callback(Context context) {
    CallContext callContext = Pac4jSolon.callContext(context);
    Optional<Credentials> credentials = casClient.getCredentials(callContext);
    if (credentials.isEmpty()) {
      context.status(400);
      context.output("Missing or invalid CAS ticket");
      return;
    }

    Optional<Credentials> validatedCredentials;
    try {
      validatedCredentials = casClient.validateCredentials(callContext, credentials.get());
    } catch (TechnicalException e) {
      LOGGER.warn("CAS ticket validation failed", e);
      context.status(401);
      context.output("CAS ticket validation failed");
      return;
    }
    if (validatedCredentials.isEmpty()) {
      context.status(401);
      context.output("CAS ticket validation failed");
      return;
    }

    Optional<UserProfile> profile =
        casClient.getUserProfile(callContext, validatedCredentials.get());
    if (profile.isEmpty()) {
      context.status(401);
      context.output("CAS authentication failed");
      return;
    }

    callContext.sessionStore().renewSession(callContext.webContext());
    Pac4jSolon.profileManager(callContext).save(true, profile.get(), false);
    context.redirect("/index");
  }

  @Get
  @Mapping(value = "/index", produces = "text/html;charset=UTF-8")
  public String index(Context context) {
    Optional<UserProfile> profile = currentProfile(context);
    if (profile.isEmpty()) {
      context.redirect("/login");
      return "";
    }

    return """
    <!doctype html>
    <html lang="zh-CN">
    <head><meta charset="UTF-8"><title>CAS 登录成功</title></head>
    <body>
        <h1>CAS 登录成功</h1>
        <p>用户：<strong>%s</strong></p>
        <p><a href="/api/profile">查看 JSON Profile</a></p>
        <p><a href="/admin">验证 Casbin admin 权限（允许）</a></p>
        <p><a href="/viewer">验证 Casbin viewer 权限（拒绝）</a></p>
        <form action="/logout" method="post"><button type="submit">退出登录</button></form>
    </body>
    </html>
    """
        .formatted(escape(profile.get().getId()));
  }

  @Get
  @Mapping("/api/profile")
  public Map<String, Object> profile(Context context) {
    Optional<UserProfile> profile = currentProfile(context);
    if (profile.isEmpty()) {
      context.status(401);
      return Map.of("error", "unauthorized");
    }

    UserProfile user = profile.get();
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("id", user.getId());
    result.put("username", user.getUsername());
    result.put("client", user.getClientName());
    result.put("roles", user.getRoles());
    result.put("attributes", user.getAttributes());
    return result;
  }

  @Get
  @Mapping("/admin")
  public Map<String, Object> admin(Context context) {
    return authorize(context, "/admin");
  }

  @Get
  @Mapping("/viewer")
  public Map<String, Object> viewer(Context context) {
    return authorize(context, "/viewer");
  }

  @Post
  @Mapping("/logout")
  public void logout(Context context) {
    CallContext callContext = Pac4jSolon.callContext(context);
    Pac4jSolon.profileManager(callContext).removeProfiles();
    context.sessionReset();
    context.redirect("/login");
  }

  private Map<String, Object> authorize(Context context, String resource) {
    Optional<UserProfile> profile = currentProfile(context);
    if (profile.isEmpty()) {
      context.status(401);
      return Map.of("error", "unauthorized");
    }

    String userId = profile.get().getId();
    if (!casbinEnforcer.enforce(userId, resource, context.method())) {
      context.status(403);
      return Map.of("error", "forbidden", "user", userId, "resource", resource);
    }

    return Map.of("message", "Casbin authorization passed", "user", userId, "resource", resource);
  }

  private Optional<UserProfile> currentProfile(Context context) {
    CallContext callContext = Pac4jSolon.callContext(context);
    ProfileManager profileManager = Pac4jSolon.profileManager(callContext);
    return profileManager.getProfile();
  }

  private String escape(String value) {
    if (value == null) {
      return "";
    }
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
  }
}
