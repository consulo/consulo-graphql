package com.intellij.lang.jsgraphql.schema;

import com.intellij.lang.jsgraphql.psi.GraphQLFile;
import com.intellij.lang.jsgraphql.schema.library.GraphQLLibraryManager;
import com.intellij.lang.jsgraphql.types.language.Document;
import com.intellij.lang.jsgraphql.types.language.SourceLocation;
import consulo.application.progress.ProgressManager;
import consulo.application.util.registry.Registry;
import consulo.language.psi.PsiFile;
import consulo.logging.Logger;
import consulo.module.content.ProjectFileIndex;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public final class GraphQLSchemaDocumentProcessor implements Predicate<PsiFile> {
    /**
     * A number chosen based on the average size estimation of GraphQL schemas.
     * For example, the GitHub schema contains approximately 1600 type definitions.
     * Can be changed via the registry option {@code graphql.schema.size.definitions.limit}.
     */
    private static final int SCHEMA_SIZE_DEFINITIONS_LIMIT_DEFAULT = 4000;

    public static final String SCHEMA_SIZE_DEFINITIONS_LIMIT_KEY = "graphql.schema.size.definitions.limit";

    public static int getSCHEMA_SIZE_DEFINITIONS_LIMIT() {
        return Registry.intValue(SCHEMA_SIZE_DEFINITIONS_LIMIT_KEY, SCHEMA_SIZE_DEFINITIONS_LIMIT_DEFAULT);
    }

    private static final Logger LOG = Logger.getInstance(GraphQLSchemaDocumentProcessor.class);

    private final Set<Document> documents = new HashSet<>();

    private final int currentLimit = getSCHEMA_SIZE_DEFINITIONS_LIMIT();
    private int totalDefinitionsCount = 0;
    private boolean limitOverflowReported = false;

    public Set<Document> getDocuments() {
        return documents;
    }

    @Override
    public boolean test(@Nullable PsiFile psiFile) {
        ProgressManager.checkCanceled();

        if (!(psiFile instanceof GraphQLFile graphQLFile)) {
            return true;
        }

        // we've reached the limit of the user's definitions, but we still need to process all the library files
        if (isTooComplex()
            && !ProjectFileIndex.getInstance(graphQLFile.getProject()).isInLibrary(graphQLFile.getVirtualFile())
            && !GraphQLLibraryManager.getInstance(graphQLFile.getProject()).isLibraryRoot(graphQLFile.getVirtualFile())) {
            return true;
        }

        Document document = graphQLFile.getDocument();

        // We need to add it no matter if it's exceeding the limit to cover the case when there is only a single, but huge file.
        // Preventing limits from being exceeded is important only for cases when there are multiple files, especially when
        // there is no config defined, e.g., a whole project scope or an incorrect config for a monorepo.
        documents.add(document);

        if (!GraphQLPsiDocumentBuilder.isInLibrary(document)) {
            totalDefinitionsCount += GraphQLPsiDocumentBuilder.getTypeDefinitionsCount(document);
        }

        if (isTooComplex() && !limitOverflowReported) {
            VirtualFile virtualFile = graphQLFile.getVirtualFile();
            LOG.warn(
                "Schema total definitions count limit exceeded: " + totalDefinitionsCount + ", file: " +
                    (virtualFile != null ? virtualFile.getPath() : "")
            );
            if (LOG.isTraceEnabled()) {
                LOG.trace(
                    documents.stream()
                        .map(it -> "file: " + getFilePath(it) + ", definitions: " + it.getDefinitions().size())
                        .collect(Collectors.joining("\n"))
                );
            }
            limitOverflowReported = true;
        }

        return true;
    }

    private static String getFilePath(Document document) {
        SourceLocation sourceLocation = document.getSourceLocation();
        String sourceName = sourceLocation != null ? sourceLocation.getSourceName() : null;
        return sourceName != null ? sourceName : "<unknown>";
    }

    public boolean isTooComplex() {
        return totalDefinitionsCount >= currentLimit;
    }
}
