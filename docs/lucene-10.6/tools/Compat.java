import java.nio.file.Path;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.IntPoint;
import org.apache.lucene.document.KnnByteVectorField;
import org.apache.lucene.document.NumericDocValuesField;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.VectorSimilarityFunction;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.KnnByteVectorQuery;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.Version;

/**
 * Writes, appends to or reads a small index with the kinds of fields Pardes's indexes hold (a stored string, text, a
 * point, a stored number, doc values, a byte vector), to see which Lucene reads what another wrote:
 *
 * <pre>
 *   java -cp lucene-core-A.jar:lucene-analysis-common-A.jar Compat.java write DIR
 *   java -cp lucene-core-B.jar:lucene-analysis-common-B.jar Compat.java read DIR      (or append DIR)
 * </pre>
 *
 * A failure is printed, not thrown: "FAILED: IndexFormatTooNewException ...".
 */
public class Compat {
    static Document doc(int i) {
        Document d = new Document();
        d.add(new StringField("id", "line-" + i, Field.Store.YES));
        d.add(new TextField("text", "בראשית ברא אלהים " + (i % 7) + " את השמים", Field.Store.NO));
        d.add(new IntPoint("book_id", i % 13));
        d.add(new StoredField("book_id", i % 13));
        d.add(new NumericDocValuesField("line_index", i));
        byte[] v = new byte[16];
        for (int k = 0; k < v.length; k++) v[k] = (byte) ((i * 31 + k * 7) % 127);
        d.add(new KnnByteVectorField("vec", v, VectorSimilarityFunction.DOT_PRODUCT));
        return d;
    }

    public static void main(String[] args) throws Exception {
        String mode = args[0];
        Path dir = Path.of(args[1]);
        System.out.println("lucene " + Version.LATEST + ": " + mode + " " + dir.getFileName());
        try (FSDirectory fs = FSDirectory.open(dir)) {
            switch (mode) {
                case "write", "append" -> {
                    IndexWriterConfig c = new IndexWriterConfig(new StandardAnalyzer());
                    c.setOpenMode(mode.equals("write") ? IndexWriterConfig.OpenMode.CREATE : IndexWriterConfig.OpenMode.APPEND);
                    try (IndexWriter w = new IndexWriter(fs, c)) {
                        int from = mode.equals("write") ? 0 : 1000;
                        for (int i = from; i < from + 200; i++) w.addDocument(doc(i));
                        w.commit();
                    }
                    System.out.println("  ok: committed");
                }
                case "read" -> {
                    try (DirectoryReader r = DirectoryReader.open(fs)) {
                        IndexSearcher s = new IndexSearcher(r);
                        int hits = s.count(new TermQuery(new Term("text", "בראשית")));
                        byte[] query = ((KnnByteVectorField) doc(5).getField("vec")).vectorValue();
                        int knn = s.search(new KnnByteVectorQuery("vec", query, 5), 5).scoreDocs.length;
                        System.out.println("  ok: " + r.numDocs() + " docs, " + r.leaves().size() + " segments, term hits " + hits + ", knn " + knn);
                    }
                }
                default -> throw new IllegalArgumentException(mode);
            }
        } catch (Exception e) {
            System.out.println("  FAILED: " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }
}
