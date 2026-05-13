package com.devtools.validchain;

import java.util.Map;

public interface MessageResolver {

    String resolve(String messageKey, String locale, Map<String, String> params);
}
