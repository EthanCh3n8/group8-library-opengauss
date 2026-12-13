import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

public final class LibraryServer {
 private static String url,user,password;
 private static LibraryStore store;
 private static Path page;

 public static void main(String[] args) throws Exception {
  Class.forName("org.opengauss.Driver");
  url=env("DB_URL","jdbc:opengauss://127.0.0.1:26000/group8_library");
  user=env("DB_USER","group8_app");password=env("DB_PASSWORD","");
  page=Paths.get(env("WEB_PAGE","index.html"));
  store=new LibraryStore(url,user,password);
  int port=Integer.parseInt(env("PORT","8080"));
  HttpServer server=HttpServer.create(new InetSocketAddress(env("BIND_ADDRESS","127.0.0.1"),port),0);
  server.createContext("/",LibraryServer::handle);
  server.setExecutor(Executors.newFixedThreadPool(8));
  server.start();
  System.out.println("Group 8 library server started, port "+port);
 }

 private static String env(String k,String value) {
  String s=System.getenv(k);return s==null?value:s;
 }

 private static Connection db() throws SQLException {
  return DriverManager.getConnection(url,user,password);
 }

 private static String json(Object v) {
  if(v==null)return "null";
  if(v instanceof Number || v instanceof Boolean)return v.toString();
  if(v instanceof Map) {
   StringJoiner j=new StringJoiner(",","{","}");
   for(Map.Entry<?,?> e:((Map<?,?>)v).entrySet())j.add(json(e.getKey().toString())+":"+json(e.getValue()));
   return j.toString();
  }
  if(v instanceof Iterable) {
   StringJoiner j=new StringJoiner(",","[","]");
   for(Object i:(Iterable<?>)v)j.add(json(i));return j.toString();
  }
  String s=v.toString();StringBuilder b=new StringBuilder("\"");
  for(int i=0;i<s.length();i++) {
   char c=s.charAt(i);
   if(c=='"' || c=='\\')b.append('\\').append(c);
   else if(c=='\n')b.append("\\n");
   else if(c=='\r')b.append("\\r");
   else if(c=='\t')b.append("\\t");
   else if(c<32)b.append(String.format("\\u%04x",(int)c));
   else b.append(c);
  }
  return b.append('"').toString();
 }

 private static List<Map<String,Object>> query(String sql,Object... args) throws SQLException {
  try(Connection c=db();PreparedStatement s=c.prepareStatement(sql)) {
   for(int i=0;i<args.length;i++)s.setObject(i+1,args[i]);
   try(ResultSet r=s.executeQuery()) {
    List<Map<String,Object>> rows=new ArrayList<>();
    ResultSetMetaData m=r.getMetaData();
    while(r.next()) {
     Map<String,Object> row=new LinkedHashMap<>();
     for(int i=1;i<=m.getColumnCount();i++)row.put(m.getColumnLabel(i),r.getObject(i));
     rows.add(row);
    }
    return rows;
   }
  }
 }

 private static int execute(String sql,Object...args) throws SQLException {
  try(Connection c=db();PreparedStatement s=c.prepareStatement(sql)) {
   for(int i=0;i<args.length;i++)s.setObject(i+1,args[i]);
   return s.executeUpdate();
  }
 }

 private static Map<String,String> form(String data) throws Exception {
  Map<String,String> m=new HashMap<>();
  if(data==null || data.isEmpty())return m;
  for(String pair:data.split("&")) {
   String[] p=pair.split("=",2);
   m.put(URLDecoder.decode(p[0],"UTF-8"),URLDecoder.decode(p.length==2?p[1]:"","UTF-8"));
  }
  return m;
 }

 private static String required(Map<String,String> m,String k,int max) {
  String v=m.get(k);
  if(v==null || v.trim().isEmpty() || v.length()>max)
   throw new IllegalArgumentException("Invalid "+k);
  return v.trim();
 }

 private static long id(Map<String,String> m,String k) {
  long value=Long.parseLong(required(m,k,18));
  if(value<=0)throw new IllegalArgumentException("Invalid "+k);
  return value;
 }

 private static String body(HttpExchange x) throws IOException {
  try(InputStream in=x.getRequestBody();ByteArrayOutputStream b=new ByteArrayOutputStream()) {
   byte[] chunk=new byte[4096];int n,total=0;
   while((n=in.read(chunk))!=-1) {
    total+=n;if(total>65536)throw new IllegalArgumentException("Form too large");
    b.write(chunk,0,n);
   }
   return new String(b.toByteArray(),StandardCharsets.UTF_8);
  }
 }

 private static void send(HttpExchange x,int status,Object value) throws IOException {
  byte[] bytes=json(value).getBytes(StandardCharsets.UTF_8);
  x.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
  x.getResponseHeaders().set("Cache-Control","no-store");
  x.sendResponseHeaders(status,bytes.length);
  x.getResponseBody().write(bytes);
 }

 private static void handle(HttpExchange x) throws IOException {
  try {
   String path=x.getRequestURI().getPath(),method=x.getRequestMethod();
   if(path.equals("/") && method.equals("GET")) {
    byte[] html=Files.readAllBytes(page);
    x.getResponseHeaders().set("Content-Type","text/html; charset=utf-8");
    x.sendResponseHeaders(200,html.length);x.getResponseBody().write(html);return;
   }
   if(!path.startsWith("/api/")) {send(x,404,Collections.singletonMap("error","Not found"));return;}
   if(method.equals("POST")) {
    String origin=x.getRequestHeaders().getFirst("Origin");
    String host=x.getRequestHeaders().getFirst("Host");
    if(origin!=null && !origin.equals("http://"+host) && !origin.equals("https://"+host)) {
     send(x,403,Collections.singletonMap("error","Origin rejected"));return;
    }
    if(!Optional.ofNullable(x.getRequestHeaders().getFirst("Content-Type")).orElse("").startsWith("application/x-www-form-urlencoded")) {
     send(x,415,Collections.singletonMap("error","Use form data"));return;
    }
   }
   Map<String,String> m=form(method.equals("POST")?body(x):x.getRequestURI().getRawQuery());
   Object response;
   if(path.equals("/api/summary") && method.equals("GET")) response=query("SELECT * FROM library_summary");
   else if(path.equals("/api/books") && method.equals("GET")) {
    String q=m.getOrDefault("q","");
    if(q.length()>160)throw new IllegalArgumentException("Query too long");
    response=query("SELECT * FROM book WHERE title ILIKE ? OR isbn ILIKE ? ORDER BY book_id","%"+q+"%","%"+q+"%");
   } else if(path.equals("/api/readers") && method.equals("GET"))
    response=query("SELECT * FROM reader ORDER BY reader_id");
   else if(path.equals("/api/loans") && method.equals("GET"))
    response=query("SELECT * FROM loan_details ORDER BY loan_id DESC");
   else if(path.equals("/api/logs") && method.equals("GET"))
    response=query("SELECT * FROM operation_log ORDER BY log_id DESC LIMIT 50");
   else if(path.equals("/api/books") && method.equals("POST")) {
    int total=Integer.parseInt(required(m,"total_copies",6));
    if(total<0 || total>100000)throw new IllegalArgumentException("Invalid copies");
    execute("INSERT INTO book(isbn,title,author,total_copies,available_copies) VALUES(?,?,?,?,?)",
      required(m,"isbn",32),required(m,"title",160),required(m,"author",100),total,total);
    response=Collections.singletonMap("ok",true);
   } else if(path.equals("/api/book-stock") && method.equals("POST")) {
    int total=Integer.parseInt(required(m,"total_copies",6));
    if(total<0 || total>100000)throw new IllegalArgumentException("Invalid copies");
    if(execute("UPDATE book SET available_copies=available_copies+(?-total_copies),total_copies=? WHERE book_id=? AND ?>=total_copies-available_copies",
      total,total,id(m,"book_id"),total)!=1)
      throw new SQLException("Book missing or copies below active loans","P0001");
    response=Collections.singletonMap("ok",true);
   } else if(path.equals("/api/readers") && method.equals("POST")) {
    if(m.getOrDefault("phone","").length()>32)throw new IllegalArgumentException("Invalid phone");
    execute("INSERT INTO reader(student_no,name,phone) VALUES(?,?,?)",
      required(m,"student_no",24),required(m,"name",80),m.getOrDefault("phone",""));
    response=Collections.singletonMap("ok",true);
   } else if(path.equals("/api/borrow") && method.equals("POST")) {
    long loan=store.borrow(id(m,"reader_id"),id(m,"book_id"));
    response=Collections.singletonMap("loan_id",loan);
   } else if(path.equals("/api/return") && method.equals("POST")) {
    store.returnBook(id(m,"loan_id"));response=Collections.singletonMap("ok",true);
   } else {send(x,405,Collections.singletonMap("error","Unsupported operation"));return;}
   send(x,200,response);
  } catch(IllegalArgumentException failure) {
   send(x,400,Collections.singletonMap("error",failure.getMessage()));
  } catch(SQLException failure) {
   String state=failure.getSQLState();
   boolean expected=state!=null&&(state.startsWith("23")||state.equals("P0001"));
   String message="P0001".equals(state)?failure.getMessage():(expected?"Data violates a unique, foreign-key, or inventory constraint":"Database operation failed");
   System.err.println("Database request failed, state="+state);
   send(x,expected?409:500,Collections.singletonMap("error",message));
  } catch(Exception failure) {
   System.err.println(failure.getClass().getSimpleName()+": "+failure.getMessage());
   send(x,500,Collections.singletonMap("error","Request failed"));
  } finally {x.close();}
 }
}

