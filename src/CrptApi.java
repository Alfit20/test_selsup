import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

public class CrptApi {
    private static final String API_URL = "https://httpbin.org/post";

    private final HttpClient httpClient;
    private final Gson gson;
    private final Semaphore semaphore;
    private final ScheduledExecutorService scheduler;

    private final int requestLimit;
    private final TimeUnit timeUnit;

    /**
     * @param timeUnit     интервал времени (секунды, минуты и т.д.)
     * @param requestLimit максимальное количество запросов в этом интервале
     */
    public CrptApi(TimeUnit timeUnit, int requestLimit) {
        if (requestLimit <= 0) {
            throw new IllegalArgumentException("requestLimit must be positive");
        }
        this.timeUnit = Objects.requireNonNull(timeUnit);
        this.requestLimit = requestLimit;

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        this.gson = new Gson();
        this.semaphore = new Semaphore(requestLimit, true);
        this.scheduler = Executors.newSingleThreadScheduledExecutor();

        // Каждую единицу времени восстанавливаем лимит
        long periodMillis = timeUnit.toMillis(1);
        scheduler.scheduleAtFixedRate(this::resetLimit, periodMillis, periodMillis, TimeUnit.MILLISECONDS);
    }

    /**
     * Отправка запроса на создание документа.
     *
     * @param document  объект документа (Java POJO)
     * @param signature строка подписи
     * @throws InterruptedException если поток был прерван во время ожидания
     * @throws IOException          если произошла ошибка при отправке
     */
    public void createDocument(Object document, String signature) {
        try {
            // Блокируем выполнение, если лимит запросов исчерпан
            semaphore.acquire();

            String json = gson.toJson(new DocumentRequest(document, signature));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            int status = response.statusCode();
            String body = response.body();

            if (status >= 200 && status < 300) {
                System.out.println("Документ успешно отправлен. Код: " + status);
                return;
            }

            if (status == 400) {
                System.err.println("Ошибка 400: Некорректный запрос. Проверь формат документа или подпись.");
            } else if (status == 401 || status == 403) {
                System.err.println("Ошибка авторизации. Токен недействителен или отсутствует.");
            } else if (status == 429) {
                System.err.println("⚠Превышен лимит запросов к API. Попробуйте позже.");
            } else if (status >= 500) {
                System.err.println("Ошибка на стороне сервера Честного знака: " + status);
            } else {
                System.err.println("Неизвестный код ответа: " + status);
            }
            System.err.println("Ответ сервера: " + body);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Поток был прерван во время ожидания семафора: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Ошибка при отправке HTTP-запроса: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("Непредвиденная ошибка: " + e.getMessage());
        }
    }

    /**
     * Завершает работу внутреннего планировщика (например, при завершении программы).
     */
    public void shutdown() {
        scheduler.shutdownNow();
    }


    /**
     * Сбрасывает количество разрешений до максимума.
     */
    private synchronized void resetLimit() {
        int toRelease = requestLimit - semaphore.availablePermits();
        if (toRelease > 0) {
            semaphore.release(toRelease);
        }
    }

    public static class ProductDocument {
        @SerializedName("doc_id")
        public String docId;

        @SerializedName("doc_type")
        public String docType;

        @SerializedName("owner_inn")
        public String ownerInn;

        @SerializedName("products")
        public Product[] products;

        public static class Product {
            @SerializedName("name")
            public String name;

            @SerializedName("quantity")
            public BigDecimal quantity;

            @SerializedName("price")
            public BigDecimal price;
        }
    }

    /**
     * Внутренний класс запроса к API.
     */
    private static class DocumentRequest {
        @SerializedName("document")
        private final Object document;

        @SerializedName("signature")
        private final String signature;

        public DocumentRequest(Object document, String signature) {
            this.document = document;
            this.signature = signature;
        }
    }
}
