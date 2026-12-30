import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;

/** Offline, one-way copy. Destination must be empty and provisioned by Hibernate. */
class Migrate {
    static final List<String> TABLES = List.of("users","categories","friend_links","articles","comments");
    static Object value(ResultSet rs, int i) throws SQLException {
        Object v=rs.getObject(i);
        if (v instanceof Timestamp ts) return ts.toInstant();
        if (v instanceof OffsetDateTime d) return d.toInstant();
        return v;
    }
    public static void main(String[] args) throws Exception {
        if (args.length!=2 || !Set.of("rehearsal","nebula").contains(args[1])) throw new IllegalArgumentException("path database");
        try (Connection src=DriverManager.getConnection("jdbc:h2:file:"+args[0]+";IFEXISTS=TRUE;ACCESS_MODE_DATA=r;MODE=MySQL","sa","");
             Connection dst=DriverManager.getConnection("jdbc:postgresql://127.0.0.1:15432/"+args[1],"nebula_app",System.getenv("NEBULA_PG_PASSWORD"))) {
            dst.setAutoCommit(false);
            try (Statement st=dst.createStatement()) {
                st.execute("LOCK TABLE users,categories,friend_links,articles,comments,article_revisions IN ACCESS EXCLUSIVE MODE");
                for(String t:TABLES) {
                    try(ResultSet exists=st.executeQuery("SELECT 1 FROM "+t+" LIMIT 1")) {
                        if(exists.next()) throw new IllegalStateException("Nonempty target: "+t);
                    }
                    try(Statement read=src.createStatement(); ResultSet rows=read.executeQuery("SELECT * FROM "+t+" ORDER BY id")) {
                        var meta=rows.getMetaData();int n=meta.getColumnCount();
                        var names=new ArrayList<String>();
                        for(int i=1;i<=n;i++) names.add(meta.getColumnName(i).toLowerCase(Locale.ROOT));
                        String cols=String.join(",",names);
                        String insert="INSERT INTO "+t+" ("+cols+") VALUES ("+String.join(",",Collections.nCopies(n,"?"))+")";
                        try(PreparedStatement ps=dst.prepareStatement(insert)) {
                            while(rows.next()) {
                                for(int i=1;i<=n;i++) ps.setObject(i,rows.getObject(i));
                                ps.executeUpdate();
                            }
                        }
                        int count=0;
                        try(ResultSet a=read.executeQuery("SELECT "+cols+" FROM "+t+" ORDER BY id");ResultSet b=st.executeQuery("SELECT "+cols+" FROM "+t+" ORDER BY id")) {
                            while(a.next()) {
                                if (!b.next()) throw new SQLException("Missing row "+t);
                                for(int i=1;i<=n;i++) if(!Objects.equals(value(a,i),value(b,i))) throw new SQLException("Mismatch: "+t+"."+names.get(i-1));
                                count++;
                            }
                            if (b.next()) throw new SQLException("Unexpected row "+t);
                        }
                        long next=1;
                        try(var seq=read.executeQuery("SELECT IDENTITY_BASE FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA='PUBLIC' AND TABLE_NAME='"+t.toUpperCase(Locale.ROOT)+"' AND COLUMN_NAME='ID'")) {
                            if (seq.next()) next=Math.max(1,seq.getLong(1));
                        }
                        st.execute("SELECT setval(pg_get_serial_sequence('"+t+"','id'),greatest("+next+",coalesce(max(id),0)+1),false) FROM "+t);
                        System.out.println(t+" verified: "+count);
                    }
                }
                dst.commit();
            } catch (Exception ex) { dst.rollback(); throw ex; }
        }
    }
}
