package ru.kinopoisk.qa;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.Keys;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.PageLoadStrategy;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.opentest4j.TestAbortedException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KinopoiskTest {
    private static final String BASE = "https://www.kinopoisk.ru";
    private static final String FILM = "/film/435/";
    private static final String ACTOR = "/name/9144/";
    private static final String TOP_MOVIES = "/lists/movies/top250/";
    private static final String TOP_SERIES = "/lists/movies/series-top250/";
    private static final String FILM_TITLE = "зеленая миля";
    private static final By SEARCH = By.cssSelector("input[name='kp_query'], input[placeholder*='Фильмы']");
    private static final By HEADINGS = By.tagName("h1");
    private static final By PROMO_DISMISS = By.xpath("//button[normalize-space(.)='Не сейчас']");
    private static final By SERIES_LINKS = By.cssSelector("a[href*='/series/']");
    private static WebDriver driver;
    private static WebDriverWait wait;

    @BeforeAll
    static void startBrowser() {
        ChromeOptions options = new ChromeOptions();
        options.setPageLoadStrategy(PageLoadStrategy.EAGER);
        options.addArguments("--window-size=1440,1000", "--lang=ru-RU");
        if (Boolean.getBoolean("headless")) {
            options.addArguments("--headless=new");
        }
        driver = new ChromeDriver(options);
        driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(25));
        wait = new WebDriverWait(driver, Duration.ofSeconds(14));
    }

    @AfterAll
    static void closeBrowser() {
        if (driver != null) {
            driver.quit();
        }
    }

    @AfterEach
    void saveEvidence(TestInfo info) {
        String id = info.getDisplayName().split(" ", 2)[0];
        try {
            Path directory = Path.of("target", "evidence");
            Files.createDirectories(directory);
            Files.write(directory.resolve(id + ".png"),
                    ((ChromeDriver) driver).getScreenshotAs(OutputType.BYTES));
        } catch (IOException | org.openqa.selenium.WebDriverException e) {
            System.out.printf("EVIDENCE %s %s%n", id, e.getClass().getSimpleName());
        }
    }

    @Test
    @DisplayName("KP-01 Поиск фильма по названию")
    void searchFilmByTitle() {
        WebElement suggestion = searchResult("Зеленая миля", FILM,
                text -> normalized(text).contains(FILM_TITLE));
        assertEquals(FILM, URI.create(suggestion.getAttribute("href")).getPath());
        observed("В подсказках найден фильм «Зеленая миля» со ссылкой /film/435/.");
    }

    @Test
    @DisplayName("KP-02 Поиск актёра и переход из подсказки")
    void openActorFromSearch() {
        Predicate<String> matchesActor = text -> normalized(text).contains("том хэнкс");
        searchResult("Том Хэнкс", ACTOR, matchesActor);
        follow(searchLinks(ACTOR), matchesActor, ACTOR);
        assertEquals("Том Хэнкс", heading(text -> text.equals("Том Хэнкс")));
        observed("Подсказка открыла /name/9144/ с заголовком «Том Хэнкс».");
    }

    @Test
    @DisplayName("KP-03 Возрастное ограничение фильма")
    void showMovieAgeRating() {
        open(FILM);
        heading(text -> normalized(text).contains(FILM_TITLE));
        String restriction = textAfterLabel("Возраст", "(\\d{1,2}\\+)");
        assertEquals("18+", restriction);
        observed("В поле «Возраст» указано " + restriction + ".");
    }

    @Test
    @DisplayName("KP-04 Длительность фильма")
    void showMovieDuration() {
        open(FILM);
        heading(text -> normalized(text).contains(FILM_TITLE));
        String duration = textAfterLabel("Время", "(\\d+ ч \\d+ мин)");
        assertEquals("3 ч 9 мин", duration);
        observed("В поле «Время» указано " + duration + ".");
    }

    @Test
    @DisplayName("KP-05 Переход к актёру из карточки фильма")
    void openActorFromMovieCast() {
        open(FILM);
        heading(text -> normalized(text).contains(FILM_TITLE));
        follow(linkTo(ACTOR), text -> text.equals("Том Хэнкс"), ACTOR);
        assertEquals("Том Хэнкс", heading(text -> text.equals("Том Хэнкс")));
        observed("Ссылка «Том Хэнкс» в карточке фильма открыла его страницу.");
    }

    @Test
    @DisplayName("KP-06 Переход к работе актёра")
    void openMovieFromActorsWorks() {
        open(ACTOR);
        heading(text -> text.equals("Том Хэнкс"));
        follow(linkTo("/film/448/"), text -> normalized(text).contains("форрест гамп"), "/film/448/");
        String name = heading(text -> normalized(text).contains("форрест гамп"));
        assertTrue(name.contains("1994"), name);
        observed("Со страницы актёра открыт «Форрест Гамп» (" + name + ").");
    }

    @Test
    @DisplayName("KP-07 Показ рейтинга фильмов")
    void showTopMovies() {
        open(TOP_MOVIES);
        assertEquals("250 лучших фильмов", heading(text -> text.equals("250 лучших фильмов")));
        visible(linkTo(FILM), text -> normalized(text).contains(FILM_TITLE));
        observed("Показан список «250 лучших фильмов», в нём есть «Зеленая миля».");
    }

    @Test
    @DisplayName("KP-08 Открытие фильма из рейтинга")
    void openMovieFromRanking() {
        open(TOP_MOVIES);
        heading(text -> text.equals("250 лучших фильмов"));
        follow(linkTo(FILM), text -> normalized(text).contains(FILM_TITLE), FILM);
        String name = heading(text -> normalized(text).contains(FILM_TITLE));
        assertTrue(name.contains("1999"), name);
        observed("Из рейтинга открыта карточка «Зеленая миля» с годом 1999.");
    }

    @Test
    @DisplayName("KP-09 Переход от рейтинга фильмов к сериалам")
    void switchToSeriesRanking() {
        open(TOP_MOVIES);
        heading(text -> text.equals("250 лучших фильмов"));
        follow(linkTo(TOP_SERIES), text -> normalized(text).contains("сериалов"), TOP_SERIES);
        assertEquals("250 лучших сериалов", heading(text -> text.equals("250 лучших сериалов")));
        observed("Ссылка на рейтинг сериалов открыла раздел «250 лучших сериалов».");
    }

    @Test
    @DisplayName("KP-10 Переход к сериалу из рейтинга")
    void openSeriesFromRanking() {
        open(TOP_SERIES);
        heading(text -> text.equals("250 лучших сериалов"));
        String expectedPath = follow(SERIES_LINKS, text -> normalized(text).contains("во все тяжкие"),
                "/series/404900/");
        String name = heading(text -> normalized(text).contains("во все тяжкие"));
        assertTrue(normalized(name).contains("во все тяжкие"), name);
        observed("Из рейтинга открыта карточка «Во все тяжкие»: " + expectedPath + ".");
    }

    private static void open(String path) {
        try {
            driver.get(BASE + path);
        } catch (WebDriverException e) {
            if (e.getMessage() == null || !e.getMessage().contains("ERR_NETWORK_CHANGED")) {
                throw e;
            }
            System.out.println("ENV Chrome сообщил ERR_NETWORK_CHANGED. Повторяем открытие страницы один раз.");
            driver.get(BASE + path);
        }
        checkAccess();
    }

    private static WebElement searchResult(String query, String path, Predicate<String> matches) {
        open("/");
        enterSearchQuery(query);
        By suggestions = searchLinks(path);
        WebDriverWait firstWait = new WebDriverWait(driver, Duration.ofSeconds(6));
        try {
            return visible(firstWait, suggestions, matches);
        } catch (TimeoutException firstAttempt) {
            System.out.printf("SEARCH Повторно открываем подсказки для «%s».%n", query);
            enterSearchQuery(query);
            return visible(suggestions, matches);
        }
    }

    private static void enterSearchQuery(String query) {
        Keys selectAll = System.getProperty("os.name").toLowerCase(Locale.ROOT)
                .contains("mac") ? Keys.COMMAND : Keys.CONTROL;
        wait.withMessage("Ввод запроса «" + query + "»").until(browser -> {
            checkAccess();
            try {
                dismissPromo(browser);
                WebElement search = findVisible(browser, SEARCH, text -> true);
                if (search == null || !search.isEnabled()) {
                    return false;
                }
                search.click();
                search.sendKeys(Keys.chord(selectAll, "a"), Keys.BACK_SPACE, query);
                return query.equals(search.getDomProperty("value"));
            } catch (StaleElementReferenceException | ElementClickInterceptedException e) {
                return false;
            }
        });
    }

    private static By searchLinks(String path) {
        return By.cssSelector("header a[href*='" + path + "'], "
                + "[role='listbox'] a[href*='" + path + "'], "
                + "[class*='suggest'] a[href*='" + path + "']");
    }

    private static By linkTo(String path) {
        return By.cssSelector("a[href='" + path + "'], a[href^='" + path + "?'], "
                + "a[href='" + BASE + path + "'], a[href^='" + BASE + path + "?']");
    }

    private static String heading(Predicate<String> matches) {
        return visible(HEADINGS, matches).getText().strip();
    }

    private static WebElement visible(By locator, Predicate<String> matches) {
        return visible(wait, locator, matches);
    }

    private static WebElement visible(WebDriverWait elementWait, By locator, Predicate<String> matches) {
        return elementWait.withMessage(() -> "Ожидаемый видимый элемент: " + locator).until(browser -> {
            checkAccess();
            try {
                dismissPromo(browser);
                return findVisible(browser, locator, matches);
            } catch (StaleElementReferenceException | ElementClickInterceptedException e) {
                return null;
            }
        });
    }

    private static WebElement findVisible(WebDriver browser, By locator, Predicate<String> matches) {
        return browser.findElements(locator).stream()
                .filter(WebElement::isDisplayed)
                .filter(element -> matches.test(element.getText().strip()))
                .findFirst().orElse(null);
    }

    private static void dismissPromo(WebDriver browser) {
        WebElement dismiss = findVisible(browser, PROMO_DISMISS, text -> true);
        if (dismiss != null) {
            dismiss.click();
        }
    }

    private static String textAfterLabel(String label, String valuePattern) {
        Pattern pattern = Pattern.compile("(?m)^" + Pattern.quote(label) + "\\s*" + valuePattern);
        return wait.withMessage("Поле карточки «" + label + "»").until(browser -> {
            checkAccess();
            Matcher text = pattern.matcher(browser.findElement(By.tagName("body")).getText()
                    .replace('\u00a0', ' '));
            return text.find() ? text.group(1).strip() : null;
        });
    }

    private static String follow(By locator, Predicate<String> matches, String expectedPath) {
        String originalWindow = driver.getWindowHandle();
        wait.withMessage(() -> "Переход по ссылке: " + locator).until(browser -> {
            checkAccess();
            try {
                dismissPromo(browser);
                WebElement link = findVisible(browser, locator, matches);
                if (link == null) {
                    return false;
                }
                link.click();
                return true;
            } catch (StaleElementReferenceException | ElementClickInterceptedException e) {
                return false;
            }
        });
        wait.withMessage("Переход на " + expectedPath).until(browser -> {
            for (String handle : browser.getWindowHandles()) {
                if (!handle.equals(originalWindow)) {
                    browser.switchTo().window(handle);
                    break;
                }
            }
            checkAccess();
            return Objects.equals(URI.create(browser.getCurrentUrl()).getPath(), expectedPath);
        });
        if (!driver.getWindowHandle().equals(originalWindow)) {
            String destinationWindow = driver.getWindowHandle();
            driver.switchTo().window(originalWindow).close();
            driver.switchTo().window(destinationWindow);
        }
        return expectedPath;
    }

    private static void checkAccess() {
        URI current = URI.create(driver.getCurrentUrl());
        String host = Objects.toString(current.getHost(), "");
        String path = Objects.toString(current.getPath(), "");
        if (host.contains("passport.yandex") || path.contains("showcaptcha") || path.contains("checkcaptcha")) {
            throw new TestAbortedException("Запрос авторизации или проверка доступа: " + host + path);
        }
        WebElement networkError = driver.findElements(By.cssSelector("#main-frame-error .error-code"))
                .stream().findFirst().orElse(null);
        if (networkError != null && networkError.getText().contains("ERR_")) {
            throw new TestAbortedException("Ошибка сети Chrome: " + networkError.getText());
        }
        String title = normalized(driver.getTitle());
        if (title.contains("вы не робот") || title.contains("доступ ограничен")) {
            throw new TestAbortedException("Кинопоиск показал страницу проверки доступа: " + driver.getTitle());
        }
    }

    private static String normalized(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static void observed(String description) {
        System.out.println("ACTUAL " + description);
    }
}
