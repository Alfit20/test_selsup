import java.util.concurrent.TimeUnit;

public class Main {
    public static void main(String[] args)  {
        CrptApi api = new CrptApi(TimeUnit.SECONDS, 5);

        CrptApi.ProductDocument doc = new CrptApi.ProductDocument();
        doc.docId = "12345";
        doc.docType = "LP_INTRODUCE_GOODS";
        doc.ownerInn = "1234567890";

        api.createDocument(doc, "подпись123");

        api.shutdown();
    }
}