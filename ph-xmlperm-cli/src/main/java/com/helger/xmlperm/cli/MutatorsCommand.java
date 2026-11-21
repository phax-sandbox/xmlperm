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

import java.io.PrintWriter;
import java.util.concurrent.Callable;

import org.jspecify.annotations.NonNull;

import com.helger.base.log.ILogHandler;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutatorSpi;
import com.helger.xmlperm.api.MutatorParam;
import com.helger.xmlperm.core.MutatorRegistry;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/**
 * The command <code>mutators</code>: list the available mutators with their parameters.
 *
 * @author Philip Helger
 */
@Command (name = "mutators",
          mixinStandardHelpOptions = true,
          description = "List the available mutators with their targets and parameters.")
public final class MutatorsCommand implements Callable <Integer>
{
  /** The model of this command, for the output streams. Injected by picocli. */
  @Spec
  CommandSpec m_aSpec;

  /** The logging options <code>-v</code> and <code>-q</code>. */
  @Mixin
  CliLogOptions m_aLogOptions;

  /** The names of the mutators to show; all if empty. */
  @Parameters (paramLabel = "NAME", arity = "0..*", description = "The names or aliases of the mutators to show (default: all).")
  String [] m_aNames;

  /** Constructor. Called by picocli. */
  public MutatorsCommand ()
  {}

  private static void _print (@NonNull final PrintWriter aPW, @NonNull final IMutatorSpi aMutator)
  {
    final StringBuilder aSB = new StringBuilder (aMutator.getName ());
    if (aMutator.getAllAliases ().isNotEmpty ())
      aSB.append (" (aliases: ").append (String.join (", ", aMutator.getAllAliases ())).append (')');
    aPW.println (aSB.toString ());
    aPW.println ("  " + aMutator.getDescription ());

    final ICommonsList <String> aTargets = new CommonsArrayList <> ();
    for (final EMutationTargetType eType : EMutationTargetType.values ())
      if (aMutator.getAllSupportedTargetTypes ().contains (eType))
        aTargets.add (eType.getID ());
    aPW.println ("  Targets: " + String.join (", ", aTargets));

    for (final MutatorParam aParam : aMutator.getAllParams ())
    {
      final StringBuilder aParamSB = new StringBuilder ("  ").append (aParam.name ());
      if (aParam.required () || aParam.repeatable ())
      {
        aParamSB.append (" (");
        if (aParam.required ())
          aParamSB.append ("required");
        if (aParam.repeatable ())
          aParamSB.append (aParam.required () ? ", " : "").append ("repeatable");
        aParamSB.append (')');
      }
      aPW.println (aParamSB.append (": ").append (aParam.description ()).toString ());
    }
  }

  /**
   * Print the mutators.
   *
   * @return {@link XmlPermCli#EXIT_OK} or {@link XmlPermCli#EXIT_FAILURE} if a name is unknown.
   */
  public Integer call ()
  {
    // The list is the result, so the headline goes to the error output
    final ILogHandler aLog = m_aLogOptions.createLogHandler (m_aSpec, true);
    final MutatorRegistry aRegistry = MutatorRegistry.getDefaultInstance ();

    final ICommonsList <IMutatorSpi> aMutators = new CommonsArrayList <> ();
    int nUnknown = 0;
    if (m_aNames == null || m_aNames.length == 0)
      aMutators.addAll (aRegistry.getAllMutators ());
    else
      for (final String sName : m_aNames)
      {
        final IMutatorSpi aMutator = aRegistry.getMutatorOfName (sName);
        if (aMutator == null)
        {
          aLog.error ("The mutator '" + sName + "' is unknown");
          nUnknown++;
        }
        else
          aMutators.add (aMutator);
      }

    final PrintWriter aPW = m_aSpec.commandLine ().getOut ();
    boolean bFirst = true;
    for (final IMutatorSpi aMutator : aMutators)
    {
      if (!bFirst)
        aPW.println ();
      bFirst = false;
      _print (aPW, aMutator);
    }
    aPW.flush ();
    return Integer.valueOf (nUnknown > 0 ? XmlPermCli.EXIT_FAILURE : XmlPermCli.EXIT_OK);
  }
}
