package com.signal;

import java.security.Principal;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class Web {
  private final Audits audits;
  private final Settings settings;

  public Web(Audits audits, Settings settings) {
    this.audits = audits;
    this.settings = settings;
  }

  @GetMapping("/login")
  String login() {
    return "login";
  }

  @GetMapping("/")
  String home(Model model, Principal p) {
    model.addAttribute("user", p.getName());
    return "home";
  }

  @GetMapping("/audits/{id}")
  String report(@PathVariable UUID id, Model model, Principal p) {
    model.addAttribute("audit", audits.view(p.getName(), id));
    return "report";
  }

  @GetMapping("/admin")
  String admin(Model model) {
    model.addAttribute(
        "queue",
        audits.db.queryForList(
            "select kind,state,count(*) as count from audit_jobs group by kind,state order by kind,state"));
    model.addAttribute(
        "usage",
        audits.db.queryForMap(
            "select count(*) as attempts,coalesce(sum(coalesce(actual_total,reserved_total)),0) as tokens,count(*) filter(where state='UNCERTAIN') as uncertain from ai_reservations where created_at>now()-interval '24 hours'"));
    model.addAttribute(
        "workers",
        audits.db.queryForList(
            "select kind,state,heartbeat,lease_until,attempts from audit_jobs where state='RUNNING' order by heartbeat desc limit 10"));
    model.addAttribute("aiEnabled", settings.aiConfigured());
    model.addAttribute(
        "model", settings.geminiModel().isBlank() ? "Not configured" : settings.geminiModel());
    model.addAttribute("egress", settings.egressVerified());
    return "admin";
  }
}
