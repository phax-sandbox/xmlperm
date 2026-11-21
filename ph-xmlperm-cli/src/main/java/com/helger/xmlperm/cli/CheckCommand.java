/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlperm.cli;

import java.nio.file.Path;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.base.log.ILogHandler;
import com.helger.xmlperm.report.XmlPermReport;

import picocli.CommandLine.Command;

/**
 * The command <code>check</code>: analyse the inputs and list their declarations, without
 * writing anything. With <code>--xsd</code> the documents are created in memory and validated.
 *
 * @author Philip Helger
 */
@Command (name = "check",
          mixinStandardHelpOptions = true,
          description = { "Check the mutation declarations of the inputs and list them, without writing anything.",
                          "With --xsd the documents are created in memory and validated against the XML Schema." })
public final class CheckCommand extends AbstractInputCommand
{
  /** Constructor. Called by picocli. */
  public CheckCommand ()
  {}

  @Override
  protected void checkArguments ()
  {}

  @Override
  protected boolean isListDeclarations ()
  {
    return true;
  }

  @Override
  @Nullable
  protected Path prepareOutputDir (@NonNull final ILogHandler aLog)
  {
    return null;
  }

  @Override
  protected void onFinished (@NonNull final ILogHandler aLog, @NonNull final XmlPermReport aReport)
  {}
}
