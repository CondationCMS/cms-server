package com.condation.cms.maven.add.types;

/*-
 * #%L
 * CondationCMS Maven Plugin
 * %%
 * Copyright (C) 2023 - 2026 CondationCMS
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 * #L%
 */

import com.condation.cms.maven.add.ExtensionSpec;
import com.condation.cms.maven.add.Question;

/**
 * Provider extension, the provided implementation has to be completed.
 */
public final class ContentFormatRendererType extends BaseType {

    private static final String FORMAT = "format";

    public ContentFormatRendererType() {
        super("content-format-renderer", "Content format renderer provider",
                Question.text(FORMAT, "Format", "html"),
                Question.text("name", "Name", "my-renderer"));
    }

    @Override
    public String render(ExtensionSpec spec) {
        return fill(spec, """
                package {{package}};

                import com.condation.cms.api.content.ContentFormatRenderer;
                import com.condation.cms.api.extensions.ContentFormatRendererProviderExtensionPoint;
                import com.condation.modules.api.annotation.Extension;

                @Extension(ContentFormatRendererProviderExtensionPoint.class)
                public class {{class}} extends ContentFormatRendererProviderExtensionPoint {

                    @Override
                    public String getFormat() {
                        return "{{format}}";
                    }

                    @Override
                    public String getName() {
                        return "{{name}}";
                    }

                    @Override
                    public ContentFormatRenderer getRenderer() {
                        throw new UnsupportedOperationException("TODO");
                    }
                }
                """,
                FORMAT, literal(spec, FORMAT), "name", literal(spec, "name"));
    }
}
