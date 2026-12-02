# Third-party models, voices and software

| Part | Source | Licence | Changes |
|---|---|---|---|
| Speech model | [Chatterbox Nano](https://huggingface.co/ResembleAI/chatterbox-nano), Resemble AI | MIT | Fine-tuned on Indian-accented English, converted to ONNX, some weights stored as 16-bit |
| Natural talking model | [Chatterbox Turbo](https://huggingface.co/ResembleAI/chatterbox-turbo), Resemble AI | MIT | Converted to ONNX, weights stored as 8-bit and 16-bit |
| Fine-tuning data | [Mozilla Common Voice](https://commonvoice.mozilla.org), Indian accent subset | CC0 | |
| Speech tokenizer, speaker encoder and flow code | CosyVoice / S3Tokenizer / CAMPPlus, as shipped with Chatterbox | Apache-2.0 / MIT | Converted to ONNX |
| Noise remover | [DPDFNet](https://huggingface.co/Ceva-IP/DPDFNet), Ceva | Apache-2.0 | None |
| Word checker | [Whisper base.en](https://huggingface.co/openai/whisper-base.en), OpenAI | MIT (Apache-2.0 on Hugging Face) | Converted to ONNX |
| Hindi voices | [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M), ONNX by onnx-community | Apache-2.0 | Weights stored as 16-bit |
| Hindi word list | [wordfreq](https://github.com/rspeer/wordfreq) | Apache-2.0 code, CC BY-SA 4.0 data | Pronunciations added |
| English voices | [CMU ARCTIC](http://festvox.org/cmu_arctic/) and [CMU INDIC](http://festvox.org/cmu_indic/) | Free for any use, notices below | Modified: voice characteristics derived from the recordings |
| Interface font | [Bricolage Grotesque](https://github.com/ateliertriay/bricolage) | OFL 1.1 | None |
| Runtime | [ONNX Runtime](https://github.com/microsoft/onnxruntime), Microsoft | MIT | None |

Built-in voice names are invented; they are not the speakers' names. Speakers' gender labels come from pitch, and some regional labels from the speaker's language.

## Chatterbox licence

MIT License

Copyright (c) 2025 Resemble AI

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## CMU ARCTIC notice


This voice is free for use for any purpose (commercial or otherwise)
subject to the pretty light restrictions detailed below.

############################################################################
###                                                                       ##
###                     Carnegie Mellon University                        ##
###                         Copyright (c) 2005                            ##
###                        All Rights Reserved.                           ##
###                                                                       ##
###  Permission to use, copy, modify,  and licence this software and its  ##
###  documentation for any purpose, is hereby granted without fee,        ##
###  subject to the following conditions:                                 ##
###   1. The code must retain the above copyright notice, this list of    ##
###      conditions and the following disclaimer.                         ##
###   2. Any modifications must be clearly marked as such.                ##
###   3. Original authors' names are not deleted.                         ##
###                                                                       ##
###  THE AUTHORS OF THIS WORK DISCLAIM ALL WARRANTIES WITH REGARD TO      ##
###  THIS SOFTWARE, INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY   ##
###  AND FITNESS, IN NO EVENT SHALL THE AUTHORS BE LIABLE FOR ANY         ##
###  SPECIAL, INDIRECT OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES            ##
###  WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN   ##
###  AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,          ##
###  ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF       ##
###  THIS SOFTWARE.                                                       ##
###                                                                       ##
############################################################################
###                                                                       ##
###  See http://www.festvox.org/cmu_arctic/ for more details              ##
###                                                                       ##
############################################################################



## CMU INDIC notice

                  Language Technologies Institute                      
                     Carnegie Mellon University                        
                       Copyright (c) 2009-2017
                        All Rights Reserved.                           
                                                                       
  Permission is hereby granted, free of charge, to use and distribute  
  this data, software and its documentation without restriction, including   
  without limitation the rights to use, copy, modify, merge, publish,  
  distribute, sublicense, and/or sell copies of this work, and to      
  permit persons to whom this work is furnished to do so, subject to   
  the following conditions:                                            
   1. The code must retain the above copyright notice, this list of    
      conditions and the following disclaimer.                         
   2. Any modifications must be clearly marked as such.                
   3. Original authors' names are not deleted.                         
   4. The authors' names are not used to endorse or promote products   
      derived from this software without specific prior written        
      permission.                                                      
                                                                       
  CARNEGIE MELLON UNIVERSITY AND THE CONTRIBUTORS TO THIS WORK         
  DISCLAIM ALL WARRANTIES WITH REGARD TO THIS SOFTWARE, INCLUDING      
  ALL IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS, IN NO EVENT   
  SHALL CARNEGIE MELLON UNIVERSITY NOR THE CONTRIBUTORS BE LIABLE      
  FOR ANY SPECIAL, INDIRECT OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES    
  WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN   
  AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,          
  ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF       
  THIS SOFTWARE.                                                       
