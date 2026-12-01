package com.example.cas;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.casbin.adapter.JDBCAdapter;
import org.casbin.jcasbin.main.Enforcer;
import org.casbin.jcasbin.model.Model;
import org.noear.solon.Solon;
import org.noear.solon.annotation.Bean;
import org.noear.solon.annotation.Configuration;

@Configuration
public class CasbinConfig {
  @Bean
  public Enforcer casbinEnforcer() throws Exception {
    try (InputStream modelInput = resource("/casbin/model.conf")) {
      Model model = Model.newModel();
      model.loadModelFromText(new String(modelInput.readAllBytes(), StandardCharsets.UTF_8));
      JDBCAdapter adapter =
          new JDBCAdapter(
              Solon.cfg().get("casbin.driver-class"),
              Solon.cfg().get("casbin.jdbc-url"),
              Solon.cfg().get("casbin.username"),
              Solon.cfg().get("casbin.password"));
      return new Enforcer(model, adapter);
    }
  }

  private InputStream resource(String path) {
    InputStream input = getClass().getResourceAsStream(path);
    if (input == null) {
      throw new IllegalStateException("Missing Casbin resource: " + path);
    }
    return input;
  }
}
