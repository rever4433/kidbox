(function () {
  "use strict";

  // 1. Mobile navigation drawer toggle
  var topbar = document.querySelector("[data-topbar]");
  var menuToggle = document.querySelector("[data-menu-toggle]");
  var mobileNav = document.querySelector("[data-mobile-nav]");

  if (topbar && menuToggle && mobileNav) {
    menuToggle.addEventListener("click", function () {
      var isOpen = topbar.classList.toggle("menu-open");
      menuToggle.setAttribute("aria-expanded", String(isOpen));
    });

    mobileNav.querySelectorAll("a").forEach(function (link) {
      link.addEventListener("click", function () {
        topbar.classList.remove("menu-open");
        menuToggle.setAttribute("aria-expanded", "false");
      });
    });
  }

  // 2. Real TV screenshot switcher (TMDB vs Offline mode)
  var previewImg = document.getElementById("preview-image");
  var previewLink = document.getElementById("preview-open-link");
  var previewCaption = document.getElementById("preview-caption");
  var previewTabs = document.querySelectorAll("[data-preview-tab]");

  if (previewImg && previewTabs.length > 0) {
    previewTabs.forEach(function (btn) {
      btn.addEventListener("click", function () {
        var src = btn.getAttribute("data-src");
        var alt = btn.getAttribute("data-alt");
        var caption = btn.getAttribute("data-caption");

        previewTabs.forEach(function (item) {
          item.classList.remove("is-active");
          item.setAttribute("aria-selected", "false");
        });

        btn.classList.add("is-active");
        btn.setAttribute("aria-selected", "true");

        if (src) {
          previewImg.setAttribute("src", src);
          if (previewLink) {
            previewLink.setAttribute("href", src);
          }
        }
        if (alt) {
          previewImg.setAttribute("alt", alt);
        }
        if (caption && previewCaption) {
          previewCaption.textContent = caption;
        }
      });
    });
  }

  // 3. Interactive CLI command tabs
  var COMMANDS = {
    adb: {
      code: [
        "# 1. 发现并连接局域网电视，下载安装最新 Release APK",
        "adb mdns services",
        "adb connect <电视IP>:5555",
        "curl -L -o kidbox.apk https://github.com/rever4433/kidbox/releases/latest/download/kidbox-v1.0.0.apk",
        "adb -s <电视IP>:5555 install -r kidbox.apk",
        "",
        "# 2. 免遥控器添加 SMB 视频源并自动触发扫描",
        "adb -s <电视IP>:5555 shell am start -n com.tvkids.app/.MainActivity \\",
        "  --es smb_host <SMB主机IP> \\",
        "  --es smb_share <共享名> \\",
        '  --es smb_name "家庭影库" \\',
        "  --ei smb_port 445"
      ].join("\n"),
      note: "✓ 如需账号密码，可追加 --es smb_user <用户> --es smb_pass <密码> --es smb_path <子目录>"
    },
    tmdb: {
      code: [
        "# 通过 ADB Intent 免遥控器写入 TMDB 密钥并自动刮削中文海报（可选）",
        "adb -s <电视IP>:5555 shell am start -n com.tvkids.app/.MainActivity \\",
        '  --es tmdb_key "<TMDB_BEARER_TOKEN_OR_V3_API_KEY>"'
      ].join("\n"),
      note: "✓ 同时支持 TMDB JWT Bearer Token 与 v3 API Key（直连 api.tmdb.org）"
    },
    source: {
      code: [
        "# 克隆仓库并编译 Release APK（已配置 debug 签名方便本地安装）",
        "git clone https://github.com/rever4433/kidbox.git",
        "cd kidbox",
        "./gradlew assembleRelease",
        "",
        "# 通过 ADB 安装到 Android TV / 电视盒子",
        "adb connect <电视IP>:5555",
        "adb install -r app/build/outputs/apk/release/app-release.apk"
      ].join("\n"),
      note: "✓ 需要 JDK 17 与 Android SDK (compileSdk 35)"
    }
  };

  var cmdPre = document.querySelector("#install-command code");
  var cmdNote = document.getElementById("command-note");
  var cmdTabs = document.querySelectorAll("[data-cmd-tab]");

  function selectCommandTab(key) {
    var entry = COMMANDS[key];
    if (!entry || !cmdPre) return;

    cmdPre.textContent = entry.code;
    if (cmdNote) {
      cmdNote.textContent = entry.note;
    }

    cmdTabs.forEach(function (tab) {
      var active = tab.getAttribute("data-cmd-tab") === key;
      tab.classList.toggle("is-active", active);
      tab.setAttribute("aria-selected", String(active));
    });
  }

  cmdTabs.forEach(function (tab) {
    tab.addEventListener("click", function () {
      selectCommandTab(tab.getAttribute("data-cmd-tab"));
    });
  });

  document.querySelectorAll("[data-select-cmd]").forEach(function (trigger) {
    trigger.addEventListener("click", function () {
      selectCommandTab(trigger.getAttribute("data-select-cmd"));
    });
  });

  // 4. Copy-to-clipboard buttons
  function copyText(text, button, defaultLabel) {
    function markCopied() {
      button.textContent = "已复制";
      button.classList.add("is-copied");
      window.setTimeout(function () {
        button.textContent = defaultLabel;
        button.classList.remove("is-copied");
      }, 1800);
    }

    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(markCopied).catch(function () {
        fallbackCopy(text, markCopied);
      });
    } else {
      fallbackCopy(text, markCopied);
    }
  }

  function fallbackCopy(text, onSuccess) {
    var area = document.createElement("textarea");
    area.value = text;
    area.setAttribute("readonly", "");
    area.style.position = "fixed";
    area.style.opacity = "0";
    document.body.appendChild(area);
    area.select();
    try {
      document.execCommand("copy");
      onSuccess();
    } catch (e) {
      // Ignore copy failure in restricted contexts
    }
    document.body.removeChild(area);
  }

  var copyCmdBtn = document.querySelector("[data-copy-command]");
  if (copyCmdBtn && cmdPre) {
    var cmdDefaultLabel = copyCmdBtn.textContent;
    copyCmdBtn.addEventListener("click", function () {
      copyText(cmdPre.textContent, copyCmdBtn, cmdDefaultLabel);
    });
  }

  document.querySelectorAll("[data-copy-target]").forEach(function (btn) {
    var defaultLabel = btn.textContent;
    btn.addEventListener("click", function () {
      var targetId = btn.getAttribute("data-copy-target");
      var target = targetId ? document.getElementById(targetId) : null;
      if (target) {
        copyText(target.textContent.trim(), btn, defaultLabel);
      }
    });
  });
})();
