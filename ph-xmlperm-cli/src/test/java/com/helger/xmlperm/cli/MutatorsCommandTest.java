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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.helger.xmlperm.cli.CliRunner.CliResult;

/**
 * Test class for class {@link MutatorsCommand}.
 *
 * @author Philip Helger
 */
public final class MutatorsCommandTest
{
  @Test
  public void testAll ()
  {
    final CliResult aResult = CliRunner.run ("mutators");
    assertEquals (aResult.err (), XmlPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (aResult.out ().contains ("values (aliases: code, text)"));
    assertTrue (aResult.out ().contains ("  values (required, repeatable): "));
    assertTrue (aResult.out ().contains ("\nunwrap\n"));
    // The headline is not part of the result
    assertFalse (aResult.out ().contains ("XMLPerm"));
    assertTrue (aResult.err ().contains ("XMLPerm"));
  }

  @Test
  public void testByName ()
  {
    CliResult aResult = CliRunner.run ("mutators", "noop");
    assertEquals (XmlPermCli.EXIT_OK, aResult.exitCode ());
    assertTrue (aResult.out ().startsWith ("identity (aliases: noop)"));

    aResult = CliRunner.run ("mutators", "identity", "unknown");
    assertEquals (XmlPermCli.EXIT_FAILURE, aResult.exitCode ());
    assertTrue (aResult.err ().contains ("The mutator 'unknown' is unknown"));
  }
}
