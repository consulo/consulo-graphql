package com.intellij.lang.jsgraphql.ide.config;

import com.intellij.lang.jsgraphql.GraphQLUtil;
import com.intellij.lang.jsgraphql.psi.GraphQLPsiUtil;
import consulo.language.psi.PsiFile;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class GraphQLConfigUtil {
  private GraphQLConfigUtil() {
  }

  public static boolean isLegacyConfig(@Nullable VirtualFile file) {
    return isLegacyConfig(file != null ? file.getName() : null);
  }

  public static boolean isLegacyConfig(@Nullable String filename) {
    return filename != null && GraphQLConfigConstants.LEGACY_CONFIG_NAMES.contains(filename.toLowerCase(Locale.ROOT));
  }

  public static boolean isConfigFile(PsiFile context) {
    VirtualFile file = GraphQLPsiUtil.getPhysicalVirtualFile(context);
    return file != null && GraphQLConfigConstants.CONFIG_NAMES.contains(file.getName());
  }

  public static @Nullable Map<String, @Nullable Object> parseMap(@Nullable Object value) {
    Map<?, ?> map = GraphQLUtil.asSafely(value, Map.class);
    if (map == null) {
      return null;
    }

    Map<String, @Nullable Object> result = new LinkedHashMap<>();
    for (Map.Entry<?, ?> entry : map.entrySet()) {
      if (entry.getKey() instanceof String key) {
        result.put(key, entry.getValue());
      }
    }
    return result;
  }
}
