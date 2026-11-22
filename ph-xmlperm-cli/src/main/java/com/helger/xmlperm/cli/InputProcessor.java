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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.log.ILogHandler;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.phoxtrot.xsd.XsdError;
import com.helger.xmlperm.core.EExpectedValidity;
import com.helger.xmlperm.core.MutationDeclaration;
import com.helger.xmlperm.core.MutationResult;
import com.helger.xmlperm.core.XmlPermAnalysis;
import com.helger.xmlperm.core.XmlPermEngine;
import com.helger.xmlperm.core.XmlPermSerializer;
import com.helger.xmlperm.report.XmlPermReport;
import com.helger.xmlperm.schematron.SchematronCheckResult;
import com.helger.xmlperm.schematron.SchematronFiredRule;
import com.helger.xmlperm.schematron.XmlPermSchematronValidator;
import com.helger.xmlperm.xsd.EXsdVerdict;
import com.helger.xmlperm.xsd.XmlPermXsdValidator;
import com.helger.xmlperm.xsd.XsdCheckResult;

/**
 * Processes the inputs of a command: analyse each input, create its documents, optionally write
 * and validate them, log the findings and collect the manifest entries.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class InputProcessor implements AutoCloseable
{
  /** The default number of validation threads */
  static final int DEFAULT_THREADS = 4;

  /**
   * The validations of a created document.
   *
   * @param xsd
   *        The XML Schema validation, <code>null</code> if not requested.
   * @param schematron
   *        The Schematron validation, <code>null</code> if not requested or not done.
   */
  private record Checks (@Nullable XsdCheckResult xsd, @Nullable SchematronCheckResult schematron)
  {}

  /**
   * A created document whose validation runs on the pool.
   *
   * @param result
   *        The created document.
   * @param filename
   *        Its file name.
   * @param checks
   *        The validation in progress.
   */
  private record Pending (@NonNull MutationResult result, @NonNull String filename, @NonNull Future <Checks> checks)
  {}

  private final ILogHandler m_aLog;
  private final XmlPermEngine m_aEngine;
  private final XmlPermXsdValidator m_aValidator;
  private final XmlPermSchematronValidator m_aSchValidator;
  private final Path m_aOutputDir;
  private final boolean m_bListDeclarations;
  private final int m_nThreads;
  private ExecutorService m_aPool;

  private int m_nFailedInputs;
  private long m_nDocuments;
  private long m_nUnmetExpectations;

  /**
   * Constructor.
   *
   * @param aLog
   *        The log handler. May not be <code>null</code>.
   * @param aEngine
   *        The engine to use. May not be <code>null</code>.
   * @param aValidator
   *        The XML Schema validator. May be <code>null</code> to not validate.
   * @param aOutputDir
   *        The directory to write the documents to. Must exist. May be <code>null</code> to not
   *        write them.
   * @param bListDeclarations
   *        <code>true</code> to log each declaration with its variant count (debug level, shown
   *        with <code>-v</code>).
   * @param nThreads
   *        The number of threads that validate the created documents. 1 validates on the calling
   *        thread. Must be &gt; 0.
   */
  InputProcessor (@NonNull final ILogHandler aLog,
                  @NonNull final XmlPermEngine aEngine,
                  @Nullable final XmlPermXsdValidator aValidator,
                  @Nullable final XmlPermSchematronValidator aSchValidator,
                  @Nullable final Path aOutputDir,
                  final boolean bListDeclarations,
                  final int nThreads)
  {
    ValueEnforcer.notNull (aLog, "Log");
    ValueEnforcer.isGT0 (nThreads, "Threads");
    ValueEnforcer.notNull (aEngine, "Engine");
    m_aLog = aLog;
    m_aEngine = aEngine;
    m_aValidator = aValidator;
    m_aSchValidator = aSchValidator;
    m_aOutputDir = aOutputDir;
    m_bListDeclarations = bListDeclarations;
    m_nThreads = nThreads;
  }

  /**
   * @return The validation pool, created on first use, <code>null</code> with a single thread.
   */
  @Nullable
  private ExecutorService _getPool ()
  {
    if (m_nThreads > 1 && m_aPool == null)
    {
      final AtomicInteger aCounter = new AtomicInteger ();
      m_aPool = Executors.newFixedThreadPool (m_nThreads, aRunnable -> {
        final Thread ret = new Thread (aRunnable, "xmlperm-validation-" + aCounter.incrementAndGet ());
        ret.setDaemon (true);
        return ret;
      });
    }
    return m_aPool;
  }

  private void _logDeclaration (@NonNull final MutationDeclaration aDecl)
  {
    final StringBuilder aSB = new StringBuilder ("  Declaration ").append (aDecl.getIndex ())
                                                                  .append (" (line ")
                                                                  .append (aDecl.getLineNumber ())
                                                                  .append (", mutator '")
                                                                  .append (aDecl.getMutatorName ())
                                                                  .append ("'): ")
                                                                  .append (aDecl.getVariantCount ())
                                                                  .append (aDecl.getVariantCount () == 1 ? " variant"
                                                                                                         : " variants");
    if (aDecl.getSchemaExpectation () != EExpectedValidity.UNSPECIFIED)
      aSB.append (", schema ").append (aDecl.getSchemaExpectation ().getID ());
    if (aDecl.getDescription () != null)
      aSB.append (" - ").append (aDecl.getDescription ());
    // Only with -v: real documents have hundreds of declarations
    m_aLog.debug (aSB.toString ());
  }

  private void _logXsdErrors (@NonNull final XsdCheckResult aCheck, final boolean bAsError)
  {
    for (final XsdError aError : aCheck.errors ())
    {
      final String sText = "  " + CliHelper.getXsdErrorText (aError);
      if (bAsError)
        m_aLog.error (sText);
      else
        m_aLog.warn (sText);
    }
  }

    private static XmlPermReport.@NonNull XsdCheck _getReportCheck (@NonNull final XsdCheckResult aCheck)
  {
    final ICommonsList <XmlPermReport.XsdError> aErrors = new CommonsArrayList <> ();
    for (final XsdError aError : aCheck.errors ())
      aErrors.add (new XmlPermReport.XsdError (aError.line () > 0 ? Integer.valueOf (aError.line ()) : null,
                                               aError.column () > 0 ? Integer.valueOf (aError.column ()) : null,
                                               aError.code ().isEmpty () ? null : aError.code (),
                                               aError.message (),
                                               aError.path ().isEmpty () ? null : aError.path ()));
    return new XmlPermReport.XsdCheck (aCheck.expected (),
                                       aCheck.verdict ().getID (),
                                       aCheck.isExpectationMet (),
                                       aErrors);
  }

  private void _checkBaseDocument (@NonNull final File aFile,
                                   @NonNull final XmlPermAnalysis aAnalysis,
                                   final XmlPermReport.@NonNull Input aInput)
  {
    final XsdCheckResult aCheck = m_aValidator.checkBaseDocument (aAnalysis);
    aInput.setBaseDocument (_getReportCheck (aCheck));
    if (aCheck.verdict () == EXsdVerdict.INVALID)
    {
      // Not a failure: the mutations may still be meaningful, but expectations of "valid" will fail
      m_aLog.warn ("The document '" + aFile.getPath () + "' without mutations is not valid against the XML Schema");
      _logXsdErrors (aCheck, false);
    }
    else
      if (aCheck.verdict () == EXsdVerdict.NO_VERDICT)
      {
        m_aLog.warn ("The XML Schema validator cannot decide about the document '" +
                     aFile.getPath () +
                     "' without mutations");
        _logXsdErrors (aCheck, false);
      }
  }

  private void _logXsdCheck (@NonNull final XsdCheckResult aCheck, @NonNull final String sFilename)
  {
    if (!aCheck.isExpectationMet ())
    {
      if (aCheck.verdict () == EXsdVerdict.NO_VERDICT)
        m_aLog.error ("'" +
                      sFilename +
                      "' is expected to be " +
                      aCheck.expected ().getID () +
                      ", but the XML Schema validator cannot decide");
      else
        m_aLog.error ("'" +
                      sFilename +
                      "' is expected to be " +
                      aCheck.expected ().getID () +
                      ", but it is " +
                      aCheck.verdict ().getID ());
      _logXsdErrors (aCheck, true);
    }
    else
      if (aCheck.verdict () == EXsdVerdict.NO_VERDICT)
        m_aLog.warn ("The XML Schema validator cannot decide about '" + sFilename + "'");
      else
        m_aLog.debug ("'" + sFilename + "' is " + aCheck.verdict ().getID () + " as expected");
  }

  private static XmlPermReport.@NonNull SchematronCheck _getReportSchematronCheck (@NonNull final SchematronCheckResult aCheck)
  {
    final ICommonsList <XmlPermReport.SchematronRule> aRules = new CommonsArrayList <> ();
    for (final SchematronFiredRule aRule : aCheck.fired ())
      aRules.add (new XmlPermReport.SchematronRule (aRule.id (),
                                                    aRule.report (),
                                                    aRule.flag (),
                                                    aRule.location (),
                                                    aRule.test (),
                                                    aRule.text ()));
    return new XmlPermReport.SchematronCheck (new CommonsArrayList <> (aCheck.toFire ()),
                                              new CommonsArrayList <> (aCheck.notToFire ()),
                                              aCheck.unchanged (),
                                              aRules,
                                              aCheck.isExpectationMet (),
                                              aCheck.error ());
  }

  private void _logSchematronCheck (@NonNull final SchematronCheckResult aCheck, @NonNull final String sFilename)
  {
    if (aCheck.isExpectationMet ())
      m_aLog.debug ("'" + sFilename + "' fired the Schematron rule(s) " + aCheck.getFiredRuleIDs () + " as expected");
    else
      if (aCheck.unchanged ())
      {
        if (aCheck.getMissingRuleIDs ().isNotEmpty ())
          m_aLog.error ("'" + sFilename + "' is expected to fire the Schematron rules of the document without mutations, but " + aCheck.getMissingRuleIDs () + " did not fire");
        if (aCheck.getUnexpectedRuleIDs ().isNotEmpty ())
          m_aLog.error ("'" + sFilename + "' is expected to fire only the Schematron rules of the document without mutations, but " + aCheck.getUnexpectedRuleIDs () + " fired as well");
      }
      else
      {
        if (aCheck.getMissingRuleIDs ().isNotEmpty ())
          m_aLog.error ("'" + sFilename + "' is expected to fire the Schematron rule(s) " + aCheck.getMissingRuleIDs () + ", but they did not fire");
        if (aCheck.getUnexpectedRuleIDs ().isNotEmpty ())
          m_aLog.error ("'" + sFilename + "' is expected not to fire the Schematron rule(s) " + aCheck.getUnexpectedRuleIDs () + ", but they fired");
      }
  }

  /**
   * Validate a created document. Thread-safe: only the validators are used, nothing is logged or
   * counted.
   */
  @NonNull
  private Checks _validate (@NonNull final MutationResult aResult,
                            final byte @NonNull [] aBytes,
                            @Nullable final SchematronCheckResult aBase)
  {
    // Decoded with the encoding of the document, which may not be UTF-8
    final XsdCheckResult aCheck = m_aValidator == null ? null
                                                       : m_aValidator.check (XmlPermSerializer.getAsString (aBytes,
                                                                                                            aResult.getDocument ()),
                                                                             aResult.getSchemaExpectation ());
    // The Schematron expects schema-valid input: a document the XML Schema rejects is not checked
    final SchematronCheckResult aSchCheck = aBase == null || aCheck != null && aCheck.verdict () == EXsdVerdict.INVALID
                                                                                                      ? null
                                                                                                      : m_aSchValidator.check (aResult,
                                                                                                                               aBytes,
                                                                                                                               aBase);
    return new Checks (aCheck, aSchCheck);
  }

  /**
   * Serialise a created document, write it if requested and validate it. Thread-safe: each document
   * is a copy of its own.
   */
  @NonNull
  private Checks _writeAndValidate (@NonNull final MutationResult aResult,
                                    @NonNull final String sFilename,
                                    final boolean bValidate,
                                    @Nullable final SchematronCheckResult aBase) throws IOException
  {
    // Serialise once - the written bytes are the validated bytes
    final byte [] aBytes = aResult.getAsBytes ();
    if (m_aOutputDir != null)
      Files.write (m_aOutputDir.resolve (sFilename), aBytes);
    return bValidate ? _validate (aResult, aBytes, aBase) : new Checks (null, null);
  }

  /**
   * Log, count and report the validations of a created document - in the order of creation.
   */
  private void _onValidated (final XmlPermReport.@NonNull Input aInput,
                             @NonNull final MutationResult aResult,
                             @NonNull final String sFilename,
                             @NonNull final Checks aChecks)
  {
    final XsdCheckResult aCheck = aChecks.xsd ();
    final SchematronCheckResult aSchCheck = aChecks.schematron ();
    if (aCheck != null)
      _logXsdCheck (aCheck, sFilename);
    if (aSchCheck != null)
    {
      if (aSchCheck.error () != null)
        m_aLog.error ("'" + sFilename + "': " + aSchCheck.error ());
      _logSchematronCheck (aSchCheck, sFilename);
    }
    // A document counts once, even if both validations fail
    if (aCheck != null && !aCheck.isExpectationMet () || aSchCheck != null && !aSchCheck.isExpectationMet ())
      m_nUnmetExpectations++;
    aInput.addDocument (XmlPermReport.Document.of (aResult,
                                                   sFilename,
                                                   aCheck == null ? null : _getReportCheck (aCheck),
                                                   aSchCheck == null ? null : _getReportSchematronCheck (aSchCheck)));
  }

  /**
   * Wait for the oldest pending validation and handle it.
   *
   * @throws IOException
   *         if writing the document failed
   */
  private void _drainOne (final XmlPermReport.@NonNull Input aInput,
                          @NonNull final ICommonsList <Pending> aPending) throws IOException
  {
    final Pending aFirst = aPending.removeFirst ();
    final Checks aChecks;
    try
    {
      aChecks = aFirst.checks ().get ();
    }
    catch (final InterruptedException ex)
    {
      Thread.currentThread ().interrupt ();
      throw new IllegalStateException ("Interrupted while validating '" + aFirst.filename () + "'", ex);
    }
    catch (final ExecutionException ex)
    {
      if (ex.getCause () instanceof final RuntimeException aRT)
        throw aRT;
      if (ex.getCause () instanceof final Error aError)
        throw aError;
      if (ex.getCause () instanceof final IOException aIO)
        throw aIO;
      throw new IllegalStateException ("Failed to process '" + aFirst.filename () + "'", ex.getCause ());
    }
    _onValidated (aInput, aFirst.result (), aFirst.filename (), aChecks);
  }

  /**
   * Process a single input.
   *
   * @param aFile
   *        The input file. Must exist. May not be <code>null</code>.
   * @param sBaseName
   *        The base name of the created documents. May not be <code>null</code>.
   * @return The report part of this input. Never <code>null</code>.
   * @throws IOException
   *         if reading the input or writing a document fails
   */
    XmlPermReport.@NonNull Input process (@NonNull final File aFile, @NonNull final String sBaseName) throws IOException
  {
    final XmlPermAnalysis aAnalysis = m_aEngine.analyze (aFile.toPath ());
    final XmlPermReport.Input ret = new XmlPermReport.Input (aFile.getPath (), sBaseName, aAnalysis);
    CliHelper.logErrors (m_aLog, aAnalysis.getErrorList ());

    if (aAnalysis.hasErrors ())
    {
      m_aLog.error ("The input '" + aFile.getPath () + "' has errors - no documents are created");
      m_nFailedInputs++;
      return ret;
    }

    final long nExpected = m_aEngine.getSettings ().isCombine () ? aAnalysis.getCombinationCount ()
                                                                 : aAnalysis.getTotalVariantCount ();
    m_aLog.info ("Analysed '" +
                 aFile.getPath () +
                 "': " +
                 aAnalysis.getAllDeclarations ().size () +
                 " declaration(s), " +
                 nExpected +
                 " document(s)");
    if (m_bListDeclarations)
      for (final MutationDeclaration aDecl : aAnalysis.getAllDeclarations ())
        _logDeclaration (aDecl);

    if (m_aValidator != null)
      _checkBaseDocument (aFile, aAnalysis, ret);
    // The document without mutations has no Schematron expectation; schematron-unchanged compares with it
    final SchematronCheckResult aBase = m_aSchValidator == null ? null : m_aSchValidator.checkBaseDocument (aAnalysis);
    if (aBase != null)
    {
      ret.setBaseDocumentSchematron (_getReportSchematronCheck (aBase));
      if (aBase.fired ().isNotEmpty ())
        m_aLog.warn ("The document '" + aFile.getPath () + "' without mutations fires the Schematron rule(s) " +
                     aBase.getFiredRuleIDs ());
    }

    // Creating documents is only needed to write or to validate them
    final boolean bValidate = m_aValidator != null || m_aSchValidator != null;
    if (m_aOutputDir != null || bValidate)
    {
      final long nUnmetBefore = m_nUnmetExpectations;
      final ExecutorService aPool = _getPool ();
      // The validations in progress, in the order of creation; handled in that order, so the output does not
      // depend on the number of threads
      final ICommonsList <Pending> aPending = new CommonsArrayList <> ();
      final long nCreated;
      try
      {
        nCreated = m_aEngine.generate (aAnalysis, aResult -> {
          final String sFilename = aResult.getSuggestedFilename (sBaseName);
          if (aPool == null)
            _onValidated (ret, aResult, sFilename, _writeAndValidate (aResult, sFilename, bValidate, aBase));
          else
          {
            // At most two documents per thread wait or are processed, so the memory stays bounded
            if (aPending.size () >= 2 * m_nThreads)
              _drainOne (ret, aPending);
            aPending.add (new Pending (aResult,
                                       sFilename,
                                       aPool.submit ( () -> _writeAndValidate (aResult, sFilename, bValidate, aBase))));
          }
        });
        while (aPending.isNotEmpty ())
          _drainOne (ret, aPending);
      }
      finally
      {
        // Only after an exception
        for (final Pending aOpen : aPending)
          aOpen.checks ().cancel (true);
      }
      m_nDocuments += nCreated;

      if (m_aOutputDir != null)
        m_aLog.info ("Wrote " + nCreated + " document(s) of '" + aFile.getPath () + "' to '" + m_aOutputDir + "'");
      if (bValidate)
      {
        final long nUnmet = m_nUnmetExpectations - nUnmetBefore;
        if (nUnmet == 0)
          m_aLog.info ("All " + nCreated + " document(s) of '" + aFile.getPath () + "' meet their expectations");
        else
          m_aLog.error (nUnmet +
                        " of " +
                        nCreated +
                        " document(s) of '" +
                        aFile.getPath () +
                        "' do not meet their expectations");
      }
    }
    return ret;
  }

  /**
   * @return <code>true</code> if an input had errors or a document did not meet its expectation.
   */
  boolean hasFailures ()
  {
    return m_nFailedInputs > 0 || m_nUnmetExpectations > 0;
  }

  /**
   * @return The number of created documents of all inputs.
   */
  long getDocumentCount ()
  {
    return m_nDocuments;
  }

  /**
   * Stop the validation threads.
   */
  public void close ()
  {
    if (m_aPool != null)
    {
      m_aPool.shutdownNow ();
      m_aPool = null;
    }
  }
}
