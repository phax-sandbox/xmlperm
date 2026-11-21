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
package com.helger.xmlperm.genericode;

import java.nio.file.Path;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.genericode.Genericode10CodeListMarshaller;
import com.helger.genericode.Genericode10Helper;
import com.helger.genericode.v10.CodeListDocument;
import com.helger.genericode.v10.ColumnSet;
import com.helger.genericode.v10.Row;
import com.helger.xmlperm.api.ICodeListLoaderSpi;

/**
 * Loads the codes of a genericode 1.0 code list with ph-genericode: the values of one column of
 * all rows, by default of the first key column.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class GenericodeCodeListLoader implements ICodeListLoaderSpi
{
  /** The format name, which is also the key of the enumeration mutator */
  public static final String FORMAT = "genericode";

  /**
   * Constructor
   */
  public GenericodeCodeListLoader ()
  {}

  @NonNull
  @Nonempty
  public String getFormat ()
  {
    return FORMAT;
  }

  @Nullable
  public ICommonsList <String> loadCodes (@NonNull final Path aFile,
                                          @Nullable final String sColumn,
                                          @NonNull final Consumer <String> aErrorHandler)
  {
    final CodeListDocument aCodeList = new Genericode10CodeListMarshaller ().read (aFile);
    if (aCodeList == null)
    {
      aErrorHandler.accept ("The file '" + aFile + "' is not a valid genericode 1.0 code list");
      return null;
    }
    final ColumnSet aColumnSet = aCodeList.getColumnSet ();
    if (aColumnSet == null || aCodeList.getSimpleCodeList () == null)
    {
      aErrorHandler.accept ("The genericode file '" + aFile + "' has no inline column set or no simple code list");
      return null;
    }

    final ICommonsList <String> aColumnIDs = Genericode10Helper.getAllColumnIDs (aColumnSet);
    String sColumnID = sColumn;
    if (sColumnID == null)
    {
      sColumnID = aColumnIDs.findFirst (x -> Genericode10Helper.isKeyColumn (aColumnSet, x));
      if (sColumnID == null)
      {
        aErrorHandler.accept ("The genericode file '" + aFile + "' has no key column - use the key 'column'");
        return null;
      }
    }
    else
      if (!aColumnIDs.contains (sColumnID))
      {
        aErrorHandler.accept ("The genericode file '" + aFile + "' has no column '" + sColumnID + "'. Available are " + aColumnIDs);
        return null;
      }

    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (final Row aRow : aCodeList.getSimpleCodeList ().getRow ())
    {
      final String sValue = Genericode10Helper.getRowValue (aRow, sColumnID);
      if (sValue != null)
        ret.add (sValue);
    }
    return ret;
  }
}
