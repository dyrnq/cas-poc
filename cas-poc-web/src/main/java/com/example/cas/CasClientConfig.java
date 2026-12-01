package com.example.cas;

import org.noear.solon.Solon;
import org.noear.solon.annotation.Bean;
import org.noear.solon.annotation.Configuration;
import org.pac4j.cas.client.CasClient;
import org.pac4j.cas.config.CasConfiguration;
import org.pac4j.cas.config.CasProtocol;

@Configuration
public class CasClientConfig {
  @Bean
  public CasClient casClient() {
    CasConfiguration configuration =
        new CasConfiguration(Solon.cfg().get("cas.login-url"), Solon.cfg().get("cas.prefix-url"));
    configuration.setProtocol(CasProtocol.CAS30);

    CasClient client = new CasClient(configuration);
    client.setName("casClient");
    client.setCallbackUrl(Solon.cfg().get("cas.callback-url"));
    client.init();
    return client;
  }
}
