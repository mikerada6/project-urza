package com.urza.catalog.converter;

import com.urza.common.enums.base.ScryfallEnum;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.usertype.UserType;

import java.io.Serializable;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Base Hibernate UserType for PostgreSQL enum arrays.
 * Converts List<E extends Enum & ScryfallEnum> to PostgreSQL enum[] and back.
 *
 * PostgreSQL expects lowercase enum names, Java uses uppercase.
 */
public abstract class PostgresEnumArrayType<E extends Enum<E> & ScryfallEnum> implements UserType<List<E>> {

    private final Class<E> enumClass;
    private final String sqlTypeName;

    protected PostgresEnumArrayType(Class<E> enumClass, String sqlTypeName) {
        this.enumClass = enumClass;
        this.sqlTypeName = sqlTypeName;
    }

    @Override
    public int getSqlType() {
        return Types.ARRAY;
    }

    @Override
    public Class<List<E>> returnedClass() {
        return (Class<List<E>>) (Class<?>) List.class;
    }

    @Override
    public boolean equals(List<E> x, List<E> y) {
        if (x == y) return true;
        if (x == null || y == null) return false;
        return x.equals(y);
    }

    @Override
    public int hashCode(List<E> x) {
        return x == null ? 0 : x.hashCode();
    }

    @Override
    public List<E> nullSafeGet(ResultSet rs, int position, SharedSessionContractImplementor session, Object owner) throws SQLException {
        Array array = rs.getArray(position);
        if (array == null) {
            return new ArrayList<>();
        }

        String[] values = (String[]) array.getArray();
        List<E> result = new ArrayList<>();

        for (String value : values) {
            if (value != null && !value.isBlank()) {
                try {
                    // Convert lowercase PostgreSQL enum to uppercase Java enum
                    result.add(Enum.valueOf(enumClass, value.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    // If unknown, try to get UNKNOWN constant
                    try {
                        result.add(Enum.valueOf(enumClass, "UNKNOWN"));
                    } catch (IllegalArgumentException ignored) {
                        // Skip if no UNKNOWN constant
                    }
                }
            }
        }

        return result;
    }

    @Override
    public void nullSafeSet(PreparedStatement st, List<E> value, int index, SharedSessionContractImplementor session) throws SQLException {
        if (value == null || value.isEmpty()) {
            st.setNull(index, Types.ARRAY);
            return;
        }

        // Convert Java enum list to lowercase string array for PostgreSQL
        String[] enumNames = value.stream()
                .map(e -> e.name().toLowerCase())
                .toArray(String[]::new);

        Connection connection = st.getConnection();
        Array array = connection.createArrayOf(sqlTypeName, enumNames);
        st.setArray(index, array);
    }

    @Override
    public List<E> deepCopy(List<E> value) {
        return value == null ? null : new ArrayList<>(value);
    }

    @Override
    public boolean isMutable() {
        return true;
    }

    @Override
    public Serializable disassemble(List<E> value) {
        return (Serializable) deepCopy(value);
    }

    @Override
    public List<E> assemble(Serializable cached, Object owner) {
        return deepCopy((List<E>) cached);
    }

    @Override
    public List<E> replace(List<E> detached, List<E> managed, Object owner) {
        return deepCopy(detached);
    }
}
