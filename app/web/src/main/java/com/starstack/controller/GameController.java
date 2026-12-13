package com.starstack.controller;

import com.starstack.model.User;
import com.starstack.repository.UserRepository;
import com.starstack.service.CatalogData;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Game center + buy game + play_game dispatch. */
@Controller
public class GameController {

    private final UserRepository users;

    @Autowired
    public GameController(UserRepository users) {
        this.users = users;
    }

    @GetMapping("/game_center")
    public String gameCenter(HttpSession session, Model model, RedirectAttributes flash2) {
        String username = (String) session.getAttribute("username");
        if (username == null) return "redirect:/login";
        User u = users.findById(username).orElse(null);
        if (u == null) return "redirect:/login";
        if (!u.hasUnlocked("游戏手柄")) {
            flash2.addFlashAttribute("error", "需要先购买「游戏手柄」");
            return "redirect:/store";
        }
        model.addAttribute("games", CatalogData.GAME_LIST);
        model.addAttribute("prices", CatalogData.GAME_PRICES);
        // SpEL 在 th:each 里无法用 ${prices[game].price} 取嵌套 map：
        //   prices[game]  -> game 被当成属性引用 -> null
        //   prices[#game] -> Thymeleaf 迭代变量在 SpEL 索引位置不受支持 ("No index")
        // 所以在这里把每个游戏的价格预先摊平成一个 bean 列表，模板直接遍历。
        model.addAttribute("gameCards", buildGameCards(CatalogData.GAME_LIST,
                CatalogData.GAME_PRICES, u));
        return "game_center";
    }

    /**
     * 游戏卡片 bean：名字 + 价格 + 是否已解锁，模板直接遍历这个列表，
     * 避免在 Thymeleaf 里对嵌套 map 做索引（SpEL 索引在 th:each 变量上不可用）。
     */
    public static class GameCard {
        private final String name;
        private final int price;
        private final boolean unlocked;
        public GameCard(String name, int price, boolean unlocked) {
            this.name = name; this.price = price; this.unlocked = unlocked;
        }
        public String getName() { return name; }
        public int getPrice() { return price; }
        public boolean isUnlocked() { return unlocked; }
    }

    private static java.util.List<GameCard> buildGameCards(
            java.util.List<String> games,
            java.util.Map<String, java.util.Map<String, Object>> prices,
            User user) {
        java.util.List<GameCard> out = new java.util.ArrayList<>();
        for (String g : games) {
            java.util.Map<String, Object> p = prices.get(g);
            int price = p == null ? 0 : ((Number) p.getOrDefault("price", 0)).intValue();
            out.add(new GameCard(g, price, user.hasUnlocked(g)));
        }
        return out;
    }

    @PostMapping("/buy_game")
    public String buyGame(@RequestParam String game,
                          HttpSession session,
                          RedirectAttributes flash2) {
        String username = (String) session.getAttribute("username");
        if (username == null) return "redirect:/login";
        User u = users.findById(username).orElse(null);
        if (u == null) return "redirect:/login";
        if (!u.hasUnlocked("游戏手柄")) {
            flash2.addFlashAttribute("error", "需要先购买「游戏手柄」");
            return "redirect:/store";
        }
        var price = CatalogData.GAME_PRICES.get(game);
        if (price == null) {
            flash2.addFlashAttribute("error", "游戏不存在");
            return "redirect:/game_center";
        }
        if (u.hasUnlocked(game)) {
            flash2.addFlashAttribute("error", "已拥有 " + game);
            return "redirect:/game_center";
        }
        int p = (int) price.get("price");
        boolean isVip = !u.getVipTier().isEmpty();
        if (isVip) p = (int) Math.round(p * 0.9);
        if (u.getPoints() < p) {
            flash2.addFlashAttribute("error", "积分不足");
            return "redirect:/game_center";
        }
        u.setPoints(u.getPoints() - p);
        u.setTotalSpent(u.getTotalSpent() + p);
        u.getUnlockedContent().add(game);
        users.save(u);
        flash2.addFlashAttribute("success", "已购买 " + game);
        return "redirect:/game_center";
    }

    @GetMapping("/play_game/{gameName}")
    public String playGame(@PathVariable String gameName,
                           HttpSession session,
                           Model model,
                           RedirectAttributes flash2) {
        String username = (String) session.getAttribute("username");
        if (username == null) return "redirect:/login";
        User u = users.findById(username).orElse(null);
        if (u == null) return "redirect:/login";
        if (!u.hasUnlocked(gameName)) {
            flash2.addFlashAttribute("error", "尚未拥有 " + gameName);
            return "redirect:/game_center";
        }
        model.addAttribute("gameName", gameName);
        model.addAttribute("gameJsFile", CatalogData.GAME_NAME_TO_JSFILE.getOrDefault(gameName, ""));
        return "play_game";
    }
}