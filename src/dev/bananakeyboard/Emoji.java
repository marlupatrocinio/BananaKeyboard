package dev.bananakeyboard;

import android.content.Context;
import android.graphics.Paint;
import java.util.ArrayList;
import java.util.List;

/** The emoji page's groups, and the ones used last. */
final class Emoji {
    static final String[] TABS = { "🕘", "😀", "👍", "🐱", "🍕", "🎮", "💡", "❤️" };
    private static final String[] GROUPS = { "",
        "😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😋 😛 😜 🤪 🤨 🧐 🤓 😎 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😫 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 🤗 🤔 🤭 🤫 😶 😐 😬 🙄 😮 🥱 😴 🤤 😵 🤐 🤢 🤮 🤧 😷 🤒 🤕 🤠 😈 👻 💀 👽 🤖 💩",
        "👍 👎 👌 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ ✋ 👋 🤚 🖐️ ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 ✍️ 💪 👀 🧠 👶 👦 👧 👨 👩 👴 👵 🤷 🤦 🙋 🏃 💃 🕺",
        "🐱 🐶 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🐺 🐴 🦄 🐝 🦋 🐌 🐞 🐢 🐍 🐙 🦀 🐠 🐬 🐳 🦈 🐘 🌵 🌲 🌴 🌱 🍀 🌸 🌹 🌻 🌙 ⭐ ✨ ⚡ 🔥 🌈 ☀️ ☁️ 🌧️ ❄️ 🌊",
        "🍕 🍔 🍟 🌭 🥪 🌮 🌯 🥚 🍳 🥞 🧀 🥓 🍗 🍖 🍝 🍜 🍣 🍱 🍚 🥗 🍞 🥐 🍌 🍎 🍊 🍋 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥥 🥑 🍅 🌽 🥕 🍦 🍩 🍪 🎂 🍰 🍫 🍬 🍿 ☕ 🍵 🥤 🍺 🍷 🥂",
        "🎮 🕹️ 👾 🎲 🎯 🧩 🏆 🥇 🥈 🥉 ⚽ 🏀 🏈 ⚾ 🎾 🏐 🎱 🏓 🥊 🎣 🎳 🎸 🎹 🥁 🎤 🎧 🎵 🎶 🎬 🎨 🎉 🎁 🎈 🎃 🎄 🚗 🚲 ✈️ 🚀 🏠 🏝️ 🗺️",
        "💡 📱 💻 ⌨️ 🖥️ 💾 💿 📷 📺 🔋 🔌 🔦 📚 📖 📝 ✏️ 📎 📌 📁 📅 📦 ✉️ 🔑 🔒 🔓 🔨 🔧 ⚙️ 🧲 💣 💰 💎 ⏰ ⏳ 🔔 🔍 🛒 🗑️ ✅ ❌ ❓ ❗ ⚠️ ♻️ ➕ ➖ ⬆️ ⬇️ ⬅️ ➡️ 💯 🆗 🆕",
        "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 💕 💞 💓 💗 💖 💘 💝 💋 💌 💐 💍 💬 💭 💤 💥 💫 💦" };

    static List<String> group(Context c, int g) {
        List<String> r = new ArrayList<>();
        Paint p = new Paint(); // (an older device's font may miss some)
        for (String e : (g == 0 ? Prefs.of(c).getString(Prefs.EMOJI, "") : GROUPS[g]).split(" ")) if (!e.isEmpty() && p.hasGlyph(e)) r.add(e);
        return r;
    }
    static void used(Context c, String e) {
        StringBuilder s = new StringBuilder(e);
        int n = 1;
        for (String x : Prefs.of(c).getString(Prefs.EMOJI, "").split(" ")) if (!x.isEmpty() && !x.equals(e) && n++ < 30) s.append(' ').append(x);
        Prefs.set(c, Prefs.EMOJI, s.toString());
    }
}
