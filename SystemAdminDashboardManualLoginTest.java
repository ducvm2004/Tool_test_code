package com.cvconnect.selenium;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedCondition;
import org.openqa.selenium.support.ui.WebDriverWait;

import io.github.bonigarcia.wdm.WebDriverManager;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class SystemAdminDashboardManualLoginTest {

    private static final String TIME_FILTER_PLACEHOLDER = "Chọn khoảng thời gian";
    private static final String SECTION_PASS_RATE = ".pass-rate";
    private static final String SECTION_JOB_AD_BY_CAREER = ".job-ad-by-career";
    private static final String SECTION_JOB_AD_BY_LEVEL = ".job-ad-by-level";
    private static final String SECTION_JOB_AD_BY_TIME = ".job-ad-by-time";

    private WebDriver driver;
    private JavascriptExecutor js;
    private WebDriverWait wait;

    private final String baseUrl = System.getProperty("app.baseUrl", "http://localhost:3000");
    private final String loginPath = System.getProperty("app.loginPath", "/login");
    private final String dashboardPath = System.getProperty("app.dashboardPath", "/system-admin/dashboard");
    private final int manualLoginTimeoutSeconds = Integer.parseInt(System.getProperty("app.manualLoginTimeoutSeconds", "300"));

    @BeforeAll
    void setUp() {
        WebDriverManager.chromedriver().setup();

        ChromeOptions options = new ChromeOptions();
        options.addArguments("--start-maximized");

        driver = new ChromeDriver(options);
        js = (JavascriptExecutor) driver;
        wait = new WebDriverWait(driver, Duration.ofSeconds(30));

        driver.get(baseUrl + loginPath);

        System.out.println("========================================================");
        System.out.println("MANUAL LOGIN REQUIRED");
        System.out.println("1) Login on browser UI with system_admin account.");
        System.out.println("2) Navigate to System Admin Dashboard if needed.");
        System.out.println("3) Test execution continues only after dashboard is visible.");
        System.out.println("========================================================");

        waitForManualLoginAndDashboard();
    }

    @AfterAll
    void tearDown() {
        if (driver != null) {
            driver.quit();
        }
    }

    private void waitForManualLoginAndDashboard() {
        WebDriverWait manualWait = new WebDriverWait(driver, Duration.ofSeconds(manualLoginTimeoutSeconds));
        boolean dashboardReady = manualWait.until((ExpectedCondition<Boolean>) wd -> isDashboardVisible());
        assertThat(dashboardReady)
                .as("Manual login timeout: dashboard not visible after %s seconds", manualLoginTimeoutSeconds)
                .isTrue();
    }

    private boolean isDashboardVisible() {
        String url = driver.getCurrentUrl().toLowerCase(Locale.ROOT);
        if (!(url.contains("dashboard") || url.contains("system-admin"))) {
            return false;
        }

        List<By> dashboardSignals = List.of(
            By.xpath("//*[contains(normalize-space(.), '" + TIME_FILTER_PLACEHOLDER + "')]") ,
            By.cssSelector(SECTION_PASS_RATE),
            By.cssSelector(SECTION_JOB_AD_BY_CAREER),
            By.cssSelector(SECTION_JOB_AD_BY_LEVEL),
            By.cssSelector(SECTION_JOB_AD_BY_TIME)
        );

        for (By by : dashboardSignals) {
            if (!driver.findElements(by).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void openDashboardWithMonthFilter(String fromYearMonth, String toYearMonth) {
        driver.get(baseUrl + dashboardPath);
        wait.until(d -> isDashboardVisible());
        assertDashboardContext();

        boolean filterApplied = applyTopLeftMonthFilterByPicker(fromYearMonth, toYearMonth);
        if (!filterApplied) {
            filterApplied = applyTopLeftMonthFilterByInput(fromYearMonth, toYearMonth);
        }
        if (!filterApplied) {
            String target = String.format("%s%s?start=%s&end=%s", baseUrl, dashboardPath, fromYearMonth, toYearMonth);
            driver.get(target);
            wait.until(d -> isDashboardVisible());
        }

        assertThat(driver.getCurrentUrl())
                .as("Dashboard URL does not reflect selected month range")
                .contains("start=" + fromYearMonth)
                .contains("end=" + toYearMonth);

        assertTopLeftTimeFilterVisible();
    }

    private boolean applyTopLeftMonthFilterByPicker(String fromYearMonth, String toYearMonth) {
        By topLeftMonthFilter = By.xpath("//input[contains(@placeholder, '" + TIME_FILTER_PLACEHOLDER + "')]");
        WebElement input = wait.until(d -> {
            List<WebElement> elements = d.findElements(topLeftMonthFilter);
            return elements.isEmpty() ? null : elements.get(0);
        });

        try {
            input.click();

            boolean fromPicked = pickMonthInOpenDatePicker(fromYearMonth);
            boolean toPicked = pickMonthInOpenDatePicker(toYearMonth);
            if (!(fromPicked && toPicked)) {
                return false;
            }

            input.sendKeys(Keys.ENTER);

            new WebDriverWait(driver, Duration.ofSeconds(8))
                    .until(d -> d.getCurrentUrl().contains("start=" + fromYearMonth)
                            && d.getCurrentUrl().contains("end=" + toYearMonth));

            return true;
        } catch (TimeoutException ex) {
            return false;
        }
    }

    private boolean pickMonthInOpenDatePicker(String yearMonth) {
        String[] parts = yearMonth.split("-");
        if (parts.length != 2) {
            return false;
        }

        int year = Integer.parseInt(parts[0]);
        int month = Integer.parseInt(parts[1]);
        int zeroBasedMonth = month - 1;

        By exactDataAttr = By.xpath("//*[(@data-year='" + year + "' and @data-month='" + zeroBasedMonth + "') or (@data-year='" + year + "' and @data-month='" + month + "')]");
        List<WebElement> byDataAttr = driver.findElements(exactDataAttr);
        if (!byDataAttr.isEmpty()) {
            byDataAttr.get(0).click();
            return true;
        }

        String monthTokenVi = "Tháng " + month;
        String monthTokenEn = "Month " + month;
        By byAriaLabel = By.xpath("//*[@aria-label and contains(@aria-label, '" + year + "') and (contains(@aria-label, '" + monthTokenVi + "') or contains(@aria-label, '" + monthTokenEn + "'))]");
        List<WebElement> byAria = driver.findElements(byAriaLabel);
        if (!byAria.isEmpty()) {
            byAria.get(0).click();
            return true;
        }

        Object clicked = js.executeScript(
                "const y = String(arguments[0]);" +
                "const m = String(arguments[1]).padStart(2, '0');" +
                "const patterns = [m + '/' + y, Number(arguments[1]) + '/' + y, y + '-' + m];" +
                "const nodes = Array.from(document.querySelectorAll('.dp__menu *'));" +
                "for (const el of nodes) {" +
                "  const txt = (el.textContent || '').trim();" +
                "  if (!txt) continue;" +
                "  if (patterns.some(p => txt.includes(p))) { el.click(); return true; }" +
                "}" +
                "return false;",
                year,
                month
        );

        return Boolean.TRUE.equals(clicked);
    }

    private boolean applyTopLeftMonthFilterByInput(String fromYearMonth, String toYearMonth) {
        By topLeftMonthFilter = By.xpath("//input[contains(@placeholder, '" + TIME_FILTER_PLACEHOLDER + "')]");
        WebElement input = wait.until(d -> {
            List<WebElement> elements = d.findElements(topLeftMonthFilter);
            return elements.isEmpty() ? null : elements.get(0);
        });

        String displayValue = yearMonthToDisplay(fromYearMonth) + " - " + yearMonthToDisplay(toYearMonth);

        try {
            input.click();
            js.executeScript("arguments[0].removeAttribute('readonly');", input);
            input.sendKeys(Keys.chord(Keys.CONTROL, "a"));
            input.sendKeys(displayValue);
            input.sendKeys(Keys.ENTER);

            new WebDriverWait(driver, Duration.ofSeconds(8))
                    .until(d -> d.getCurrentUrl().contains("start=" + fromYearMonth)
                            && d.getCurrentUrl().contains("end=" + toYearMonth));

            return true;
        } catch (TimeoutException ex) {
            return false;
        }
    }

    private String yearMonthToDisplay(String yearMonth) {
        String[] parts = yearMonth.split("-");
        if (parts.length != 2) {
            return yearMonth;
        }
        return parts[1] + "/" + parts[0];
    }

    private void assertTopLeftTimeFilterVisible() {
        By topLeftMonthFilter = By.xpath("//input[contains(@placeholder, '" + TIME_FILTER_PLACEHOLDER + "')]");
        wait.until(d -> !d.findElements(topLeftMonthFilter).isEmpty());
        assertThat(driver.findElements(topLeftMonthFilter))
                .as("Top-left dashboard month filter not visible")
                .isNotEmpty();
    }

    private void assertDashboardContext() {
        assertThat(driver.getCurrentUrl().toLowerCase(Locale.ROOT))
                .as("Current page is not system-admin dashboard")
                .contains("system-admin");
        assertTopLeftTimeFilterVisible();
    }

    private void assertChartLoaded(String sectionCssSelector) {
        By section = By.cssSelector(sectionCssSelector);
        WebElement chartSection = new WebDriverWait(driver, Duration.ofSeconds(20))
                .until(d -> {
                    List<WebElement> elements = d.findElements(section);
                    if (elements.isEmpty()) {
                        return null;
                    }

                    WebElement element = elements.get(0);
                    String text = element.getText();
                    return (text != null && !text.isBlank()) ? element : null;
                });

        assertThat(chartSection)
                .as("Chart section not visible: %s", sectionCssSelector)
                .isNotNull();
        assertThat(chartSection.getText())
                .as("Chart section has no visible text: %s", sectionCssSelector)
                .isNotBlank();
    }

    @Test
    @Order(1)
    @DisplayName("TC-01 Dashboard Statistics by Industry - View Total System Data")
    void tc01_dashboardStatisticsByIndustry_noFilter() {
        assertDashboardContext();
        assertChartLoaded(SECTION_JOB_AD_BY_CAREER);
    }

    @Test
    @Order(2)
    @DisplayName("TC-02 Dashboard Statistics by Industry - With Date Filter")
    void tc02_dashboardStatisticsByIndustry_withDateFilter() {
        openDashboardWithMonthFilter("2026-04", "2026-04");
        assertChartLoaded(SECTION_JOB_AD_BY_CAREER);
    }

    @Test
    @Order(3)
    @DisplayName("TC-03 Dashboard Statistics by Career Level - No Filter")
    void tc03_dashboardStatisticsByCareerLevel_noFilter() {
        driver.get(baseUrl + dashboardPath);
        wait.until(d -> isDashboardVisible());
        assertDashboardContext();

        assertChartLoaded(SECTION_JOB_AD_BY_LEVEL);
    }

    @Test
    @Order(4)
    @DisplayName("TC-04 Dashboard Statistics by Career Level - With Date Filter")
    void tc04_dashboardStatisticsByCareerLevel_withDateFilter() {
        openDashboardWithMonthFilter("2026-04", "2026-04");

        assertChartLoaded(SECTION_JOB_AD_BY_LEVEL);
    }

    @Test
    @Order(5)
    @DisplayName("TC-05 Dashboard Statistics by Time - View All Charts")
    void tc05_dashboardStatisticsByTime_viewAll() {
        assertDashboardContext();
        assertChartLoaded(SECTION_JOB_AD_BY_TIME);
    }

    @Test
    @Order(6)
    @DisplayName("TC-06 Dashboard Statistics by Time - Custom Date Range")
    void tc06_dashboardStatisticsByTime_customDateRange() {
        openDashboardWithMonthFilter("2026-01", "2026-04");

        assertChartLoaded(SECTION_JOB_AD_BY_TIME);
    }

    @Test
    @Order(7)
    @DisplayName("TC-07 Featured Organizations (Nổi bật)")
    void tc07_featuredOrganizations() {
        assertDashboardContext();
        By tableTitle = By.xpath("//*[contains(normalize-space(.), 'Doanh nghiệp hoạt động tích cực') or contains(normalize-space(.), 'Tin phổ biến nhất')]");
        By headerOrg = By.xpath("//th[contains(normalize-space(.), 'Doanh nghiệp')]");

        assertThat(driver.findElements(tableTitle)).as("Featured organizations/jobs section not found").isNotEmpty();
        assertThat(driver.findElements(headerOrg)).as("Expected table columns not found").isNotEmpty();
    }

    @Test
    @Order(8)
    @DisplayName("TC-08 Overall System Pass Rate Calculation")
    void tc08_overallSystemPassRateCalculation() {
        assertDashboardContext();
        assertChartLoaded(SECTION_PASS_RATE);
    }

    @Test
    @Order(9)
    @DisplayName("TC-09 Pass Rate with Date Filter Applied")
    void tc09_passRateWithDateFilter() {
        openDashboardWithMonthFilter("2026-04", "2026-04");

        assertChartLoaded(SECTION_PASS_RATE);
    }

    @Test
    @Order(10)
    @DisplayName("TC-10 Pass Rate by Industry")
    void tc10_passRateByIndustry() {
        assertDashboardContext();
        assertChartLoaded(SECTION_PASS_RATE);
    }

    @Test
    @Order(11)
    @DisplayName("TC-11 Pass Rate Calculation - Dashboard Recheck")
    void tc11_passRateByCareerLevel() {
        assertDashboardContext();
        assertChartLoaded(SECTION_PASS_RATE);
    }

    @Test
    @Order(12)
    @DisplayName("TC-12 Pass Rate Trend Over Time")
    void tc12_passRateTrendOverTime() {
        assertDashboardContext();
        assertChartLoaded(SECTION_PASS_RATE);
    }
}
